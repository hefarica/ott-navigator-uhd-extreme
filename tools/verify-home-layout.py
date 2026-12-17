#!/usr/bin/env python3
"""Compare REA Home XML geometry; never reports product/device acceptance."""
import argparse
import hashlib
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

BOUND = re.compile(r'^\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]$')

class Blocked(ValueError):
    pass


def sha(data):
    return hashlib.sha256(data).hexdigest()


def bounds(node):
    m = BOUND.fullmatch(node.get('bounds', ''))
    if not m:
        raise ValueError('missing or invalid bounds')
    x1, y1, x2, y2 = map(int, m.groups())
    if x2 <= x1 or y2 <= y1:
        raise ValueError('nonpositive bounds')
    return [x1, y1, x2, y2]


def node_id(node):
    return node.get('resource-id', '').split(':id/')[-1]


def unique(items, label):
    items = list(items)
    if len(items) != 1:
        raise ValueError(f'{label}: expected one node; found {len(items)}')
    return items[0]


def load_xml(data, package):
    if b'<!DOCTYPE' in data.upper() or b'<!ENTITY' in data.upper():
        raise ValueError('DTD or entity declarations rejected')
    root = ET.fromstring(data)
    if root.tag != 'hierarchy':
        raise ValueError('expected uiautomator hierarchy')
    nodes = [n for n in root.iter('node') if n.get('package') == package]
    if not nodes:
        raise ValueError('target package absent')
    parent = {child: p for p in root.iter() for child in p}
    # Select an outermost full application rectangle, not a child or system overlay.
    outer = [n for n in nodes if not any(a.get('package') == package for a in ancestors(n, parent))]
    top = unique(outer, 'outermost application viewport')
    x1, y1, x2, y2 = bounds(top)
    if (x1, y1) != (0, 0):
        raise Blocked('viewport has nonzero origin; measure insets and provide equivalent reference')
    return root, nodes, parent, (x2, y2)


def ancestors(node, parent):
    while node in parent:
        node = parent[node]
        yield node


def visible(node, parent, w, h):
    for n in [node, *ancestors(node, parent)]:
        if n.get('visible-to-user') == 'false':
            return False
    x1, y1, x2, y2 = bounds(node)
    return max(0, x1) < min(w, x2) and max(0, y1) < min(h, y2)


def reference_nodes(contract, nodes, parent):
    def by_id(id):
        return unique((n for n in nodes if node_id(n) == id), id)
    out = {'wallpaper':by_id('app_wallpaper'), 'rail':by_id('side_menu_holder'),
           'main_group':by_id('home_grid'), 'secondary_group':by_id('home_btm_grid'),
           'clock':by_id('home_time'), 'date':by_id('home_date')}
    rail_icons = sorted((n for n in out['rail'].iter('node') if node_id(n) == 'menu_button_icon'), key=lambda n: bounds(n)[1])
    if len(rail_icons) != 7:
        raise ValueError('rail icon count differs from contract')
    for i,n in enumerate(rail_icons,1):
        out[f'rail_icon_{i}'] = n
        out[f'rail_slot_{i}'] = next((a for a in ancestors(n,parent) if a.get('focusable')=='true' or a.get('clickable')=='true'), None)
        if out[f'rail_slot_{i}'] is None:
            raise ValueError('rail action ancestor missing')
    for row in contract['elements']:
        if row['role'] != 'action' or 'label_es' not in row:
            continue
        k = row['id']
        group = out[row['parent']]
        label = unique((n for n in group.iter('node') if node_id(n)=='item_title' and n.get('text')==row['label_es']), k+' label')
        holder = next((a for a in ancestors(label,parent) if node_id(a)=='item_holder'),None)
        if holder is None:
            raise ValueError(k+' item_holder missing')
        out[k],out[k+'_label'] = holder,label
        out[k+'_icon'] = unique((n for n in holder.iter('node') if node_id(n)=='item_icon'), k+' icon')
    return out


def candidate_nodes(contract, nodes):
    return {row['id']:unique((n for n in nodes if node_id(n)==row['candidate_test_tag']),row['candidate_test_tag']) for row in contract['elements']}


def verify(contract, data, mode):
    if mode not in ('reference','candidate'):
        raise ValueError('unknown mode')
    if mode == 'reference' and sha(data) != contract['source']['xml_sha256']:
        raise ValueError('reference XML SHA-256 mismatch; never replace receipt with fixture')
    pkg = contract['source' if mode=='reference' else 'target']['package']
    root,nodes,parent,(w,h) = load_xml(data,pkg)
    rw,rh=contract['source']['viewport_px']
    p=contract['policy']
    if mode=='reference' and (w,h)!=(rw,rh):
        raise ValueError('reference viewport mismatch')
    if abs((w/h)/(rw/rh)-1)>p['same_aspect_relative_tolerance']:
        raise Blocked('different aspect ratio: new runtime reference needed')
    actual=reference_nodes(contract,nodes,parent) if mode=='reference' else candidate_nodes(contract,nodes)
    issues=[]
    measurements=[]
    if len(set(actual.values())) != len(actual):
        issues.append('multiple contract elements refer to the same node')
    for row in contract['elements']:
        k=row['id']; n=actual[k]; b=bounds(n); e=row['bounds_px']
        errors=[]
        if not visible(n,parent,w,h): errors.append('not visible or outside viewport')
        if mode=='reference':
            if b!=e: errors.append(f'exact bounds mismatch {b} != {e}')
        else:
            if row.get('parent') and actual[row['parent']] not in set(ancestors(n,parent)):
                errors.append('unexpected semantic parent')
            if row['role']=='label' and n.get('text')!=row['label_es']:
                errors.append('visible Spanish label mismatch')
            if row['role']=='action':
                if n.get('enabled')!='true' or n.get('focusable')!='true' or n.get('clickable')!='true':
                    errors.append('action not enabled, focusable and clickable')
                if row.get('label_es') and (n.get('content-desc') or n.get('text')) != row['label_es']:
                    errors.append('accessible action label mismatch')
                if k.startswith('rail_slot_') and not (n.get('content-desc') or n.get('text')):
                    errors.append('rail action has no accessible name')
            edges=[1,2,3] if row['role']=='dynamic_text' else [0,1,2,3]
            for i in edges:
                norm=w if i%2==0 else h; refnorm=rw if i%2==0 else rh
                if abs(b[i]/norm-e[i]/refnorm)>p['absolute_normalized_edge_tolerance']+1e-9:
                    errors.append(f'edge {i} outside tolerance')
            if row['role']!='dynamic_text' and abs((b[2]-b[0])/w-(e[2]-e[0])/rw)>p['absolute_normalized_size_tolerance']+1e-9:
                errors.append('width outside tolerance')
            if abs((b[3]-b[1])/h-(e[3]-e[1])/rh)>p['absolute_normalized_size_tolerance']+1e-9:
                errors.append('height outside tolerance')
            if row['role']=='icon' and abs((b[2]-b[0])/(b[3]-b[1])-1)>p['square_icon_ratio_tolerance']:
                errors.append('icon is not square')
        issues.extend(f'{k}: {s}' for s in errors)
        measurements.append({'id':k,'bounds':b,'normalized':[round(b[i]/(w if i%2==0 else h),9) for i in range(4)],'issues':errors})
    if mode=='candidate':
        ratios=[]
        for a,b in [('live_icon','search_icon'),('guide_icon','radio_icon'),('library_icon','settings_icon')]:
            ba,bb=bounds(actual[a]),bounds(actual[b]); ratio=(ba[2]-ba[0])/(bb[2]-bb[0]); ratios.append(ratio)
            if abs(ratio/contract['invariants']['primary_to_secondary_icon_ratio']-1)>p['primary_secondary_icon_ratio_relative_tolerance']:
                issues.append(f'{a}/{b}: primary-secondary icon size ratio mismatch')
        for n in nodes:
            if n.get('text') in {'OTT NAVIGATOR UHD EXTREME','Live / EPG','Settings (gated)','Device profile'} and visible(n,parent,w,h):
                issues.append('old technical header or tab visible in Home XML')
    return {'status':'GEOMETRY_PASS' if not issues else 'GEOMETRY_FAIL','mode':mode,'package':pkg,'viewport':[w,h],'xml_sha256':sha(data),'element_count':len(measurements),'measurements':measurements,'issues':issues,'scope':'XML geometry and specified semantics only; no runtime effects, PNG appearance, navigation or product/device certification','rea0_gate':'OPEN'}


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mode',choices=['reference','candidate'],required=True)
    parser.add_argument('--contract',type=Path,required=True)
    parser.add_argument('--xml',type=Path,required=True)
    args=parser.parse_args()
    try:
        data=args.contract.read_bytes(); contract=json.loads(data)
        result=verify(contract,args.xml.read_bytes(),args.mode)
        result['contract_sha256']=sha(data)
        print(json.dumps(result,ensure_ascii=False,indent=2))
        return 0 if result['status']=='GEOMETRY_PASS' else 1
    except Blocked as e:
        print(json.dumps({'status':'BLOCKED','reason':str(e),'rea0_gate':'OPEN'},ensure_ascii=False))
        return 2
    except (ValueError,KeyError,OSError,ET.ParseError) as e:
        print(json.dumps({'status':'GEOMETRY_FAIL','reason':str(e),'rea0_gate':'OPEN'},ensure_ascii=False))
        return 1

if __name__=='__main__':
    sys.exit(main())

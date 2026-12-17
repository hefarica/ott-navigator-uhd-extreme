#!/usr/bin/env python3
"""Synthetic XML tests of the verifier. Never device/port acceptance."""
import copy
import importlib.util
import json
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

HERE=Path(__file__).resolve().parent
SPEC=importlib.util.spec_from_file_location('visual_verifier',HERE/'verify-home-layout.py')
V=importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(V)
CONTRACT=json.loads((HERE.parent/'docs/HOME-LAYOUT-CONTRACT.json').read_text(encoding='utf-8'))
PKG=CONTRACT['target']['package']


def fixture(scale=1):
    h=ET.Element('hierarchy',rotation='0')
    top=ET.SubElement(h,'node',{'package':PKG,'bounds':f'[0,0][{1280*scale},{900*scale}]'})
    lookup={}
    for row in CONTRACT['elements']:
        # Contract can list children after or before parents; all parents here are already present.
        b=[v*scale for v in row['bounds_px']]
        attrs={'package':PKG,'resource-id':PKG+':id/'+row['candidate_test_tag'],'bounds':f'[{b[0]},{b[1]}][{b[2]},{b[3]}]','enabled':'true','focusable':'false','clickable':'false'}
        if row['role']=='action':
            attrs.update({'focusable':'true','clickable':'true','content-desc':row.get('label_es',row['id'])})
        if row['role']=='label': attrs['text']=row['label_es']
        if row['id']=='clock': attrs['text']='18:03'
        if row['id']=='date': attrs['text']='viernes, 11 diciembre'
        n=ET.SubElement(lookup[row['parent']] if row.get('parent') else top,'node',attrs)
        lookup[row['id']]=n
    return h,lookup


def tobytes(root): return ET.tostring(root,encoding='utf-8')

class VisualContractTests(unittest.TestCase):
    def verify(self,root):return V.verify(CONTRACT,tobytes(root),'candidate')
    def test_complete_geometry(self):
        root,_=fixture();r=self.verify(root);self.assertEqual(r['status'],'GEOMETRY_PASS');self.assertEqual(r['element_count'],len(CONTRACT['elements']));self.assertEqual(r['rea0_gate'],'OPEN')
    def test_same_aspect_2x(self): self.assertEqual(self.verify(fixture(2)[0])['status'],'GEOMETRY_PASS')
    def test_shift_rejected(self):
        root,n=fixture();n['main_group'].set('bounds','[510,346][870,494]');self.assertEqual(self.verify(root)['status'],'GEOMETRY_FAIL')
    def test_different_aspect_blocked(self):
        root,_=fixture();root[0].set('bounds','[0,0][1280,720]');
        with self.assertRaises(V.Blocked):self.verify(root)
    def test_wrong_package(self):
        root,_=fixture();
        for n in root.iter('node'):n.set('package','other.app')
        with self.assertRaisesRegex(ValueError,'package absent'):self.verify(root)
    def test_missing_tag(self):
        root,n=fixture();n['search'].set('resource-id','lost');
        with self.assertRaisesRegex(ValueError,'found 0'):self.verify(root)
    def test_duplicate_tag(self):
        root,n=fixture();root[0].append(copy.deepcopy(n['live']));
        with self.assertRaisesRegex(ValueError,'found 2'):self.verify(root)
    def test_disabled_action(self):
        root,n=fixture();n['radio'].set('enabled','false');self.assertIn('radio: action not enabled, focusable and clickable',self.verify(root)['issues'])
    def test_label_changed(self):
        root,n=fixture();n['guide_label'].set('text','Otro');self.assertIn('guide_label: visible Spanish label mismatch',self.verify(root)['issues'])
    def test_wrong_parent(self):
        root,n=fixture();n['main_group'].remove(n['live']);n['secondary_group'].append(n['live']);self.assertIn('live: unexpected semantic parent',self.verify(root)['issues'])
    def test_icon_deformation(self):
        root,n=fixture();n['live_icon'].set('bounds','[508,366][580,424]');self.assertIn('live_icon: icon is not square',self.verify(root)['issues'])
    def test_dynamic_clock_width_ignored(self):
        root,n=fixture();n['clock'].set('bounds','[1140,32][1236,70]');n['clock'].set('text','9:30');self.assertEqual(self.verify(root)['status'],'GEOMETRY_PASS')
    def test_old_header_rejected(self):
        root,_=fixture();ET.SubElement(root[0],'node',{'package':PKG,'text':'OTT NAVIGATOR UHD EXTREME','bounds':'[10,5][550,40]'});self.assertIn('old technical header or tab visible in Home XML',self.verify(root)['issues'])
    def test_reference_hash_mismatch(self):
        with self.assertRaisesRegex(ValueError,'SHA-256 mismatch'):V.verify(CONTRACT,tobytes(fixture()[0]),'reference')
    def test_hidden_ancestor(self):
        root,n=fixture();n['main_group'].set('visible-to-user','false');self.assertEqual(self.verify(root)['status'],'GEOMETRY_FAIL')
    def test_reference_normalized_contract(self):
        for row in CONTRACT['elements']:
            self.assertEqual(row['bounds_normalized'],[round(x/(1280 if i%2==0 else 900),9) for i,x in enumerate(row['bounds_px'])])
    def test_reference_counts(self):
        rows=CONTRACT['elements'];self.assertEqual(sum(r['role']=='action' and 'label_es' in r for r in rows),6);self.assertEqual(sum(r['id'].startswith('rail_slot_') for r in rows),7)
    def test_reject_dtd(self):
        with self.assertRaisesRegex(ValueError,'DTD'):V.verify(CONTRACT,b'<!DOCTYPE hierarchy><hierarchy/>','candidate')

if __name__=='__main__': unittest.main(verbosity=2)

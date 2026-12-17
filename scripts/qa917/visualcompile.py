"""Compile the packaged image policy via a positive list of numeric Python AST nodes.

CVP1 is a bounded straight-line stack program. All numbers use big-endian
encoding. The header has a four-byte magic, u16 instruction and slot counts.
The code includes u8 slot indexes and f64 literal operands. Four results are
left on the stack, followed in the file by the CRC32 of header and code.
This protects structure and consistency. APK signing and asset pins protect
authenticity. This module never imports or executes the source it compiles.
"""
import ast
import math
from pathlib import Path
import re
import struct
import zlib

_INPUTS = ("intensity", "clean", "detail", "vibrance", "micro", "grain",
           "edges", "motion", "chroma", "text", "mode", "advice")
_BINARY = {ast.Add: 3, ast.Sub: 4, ast.Mult: 5}
_FUNCTIONS = {"min": (6, 2), "max": (7, 2), "abs": (8, 1)}


def _require(condition, message):
    if not condition:
        raise ValueError("Visual policy: " + message)


def compile_visual(path: Path) -> bytes:
    """Return validated and deterministic CVP1 bytes from one Python function."""
    raw = Path(path).read_bytes()
    _require(0 < len(raw) <= 16384, "invalid source size")
    tree = ast.parse(raw.decode("utf-8"), mode="exec")
    body = tree.body
    if body and ast.get_docstring(tree, clean=False) is not None:
        body = body[1:]
    _require(len(body) == 1 and type(body[0]) is ast.FunctionDef,
             "expected a single function")
    f = body[0]
    args = f.args
    _require(f.name == "visual" and not f.decorator_list and f.returns is None
             and not getattr(f, "type_params", None)
             and not args.posonlyargs and not args.kwonlyargs and not args.vararg
             and not args.kwarg and not args.defaults and not args.kw_defaults
             and tuple(a.arg for a in args.args) == _INPUTS
             and all(a.annotation is None for a in args.args), "invalid signature")
    statements = f.body
    ret = statements[-1]
    _require(type(ret) is ast.Return and type(ret.value) is ast.Tuple
             and len(ret.value.elts) == 4, "expected four results")
    slots = {n: i for i, n in enumerate(_INPUTS)}
    code = bytearray()
    stack = count = 0

    def emit(op, delta, operand=b""):
        nonlocal stack, count
        count += 1
        stack += delta
        _require(0 <= stack <= 24 and count <= 512, "program exceeds limits")
        code.append(op)
        code.extend(operand)

    def expr(node, depth=0):
        _require(depth <= 20, "expression too deep")
        if type(node) is ast.Name and node.id in slots:
            emit(1, 1, bytes([slots[node.id]]))
        elif type(node) is ast.Constant and type(node.value) in (int, float):
            _require(abs(node.value) <= 4096 and math.isfinite(node.value), "literal")
            emit(2, 1, struct.pack(">d", node.value))
        elif type(node) is ast.BinOp and type(node.op) in _BINARY:
            expr(node.left, depth + 1)
            expr(node.right, depth + 1)
            emit(_BINARY[type(node.op)], -1)
        elif type(node) is ast.UnaryOp and type(node.op) is ast.USub:
            expr(node.operand, depth + 1)
            emit(9, 0)
        elif type(node) is ast.Call and type(node.func) is ast.Name and node.func.id in _FUNCTIONS:
            op, arity = _FUNCTIONS[node.func.id]
            _require(not node.keywords and len(node.args) == arity, "invalid call")
            for arg in node.args:
                expr(arg, depth + 1)
            emit(op, 1 - arity)
        else:
            raise ValueError("Visual policy: unsupported expression at line " + str(node.lineno))

    for node in statements[:-1]:
        _require(type(node) is ast.Assign and len(node.targets) == 1
                 and type(node.targets[0]) is ast.Name, "unsupported assignment")
        target = node.targets[0].id
        _require(len(slots) < 64 and re.fullmatch("[a-z][a-z0-9_]{0,31}", target)
                 and target not in slots and target not in _FUNCTIONS,
                 "invalid local")
        expr(node.value)
        _require(stack == 1, "assignment stack")
        emit(10, -1, bytes([len(slots)]))
        slots[target] = len(slots)
    for result in ret.value.elts:
        expr(result)
    _require(stack == 4, "results stack")
    data = struct.pack(">4sHH", b"CVP1", count, len(slots)) + code
    return data + struct.pack(">I", zlib.crc32(data))


if __name__ == "__main__":
    import sys
    if len(sys.argv) != 3:
        raise SystemExit("python3 visualcompile.py visual.py vision.bin")
    Path(sys.argv[2]).write_bytes(compile_visual(Path(sys.argv[1])))

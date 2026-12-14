"""Compare two 9.5.6 GLSL fragments on Mesa EGL/GLES2 with an opaque test signal."""
import argparse
import ctypes as c
import importlib.util
import random
from pathlib import Path

from shader import adapt

fixture = Path(__file__).resolve().parents[3] / "app/src/test/python/test-edge-aware-denoise.py"
spec = importlib.util.spec_from_file_location("mesa", fixture)
mesa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mesa)
gl, width, height = mesa.gl, mesa.width, mesa.height
mesa.shaders["VERTEX"] = mesa.shaders["VERTEX"].replace("vUv", "uv")


def pattern():
    rng = random.Random(956)
    pixels = bytearray()
    for y in range(height):
        for x in range(width):
            if x < 960:
                rgb = (255 * (x % 2),) * 3
            elif x < 1920:
                rgb = (148, 122, 128) if x % 2 else (128, 128, 128)
            elif x < 2880:
                rgb = (76, 96, 101)
            else:
                rgb = (128 + rng.randint(-3, 3),) * 3
            pixels.extend((*rgb, 255))
    return bytes(pixels)


def prepare(source):
    mesa.shaders["FRAGMENT"] = source.decode("utf-8")
    program = mesa.shader_program()
    gl.glUseProgram(program)
    pos = gl.glGetAttribLocation(program, b"aPosition")
    vertices = (c.c_float * 8)(-1, -1, 1, -1, -1, 1, 1, 1)
    gl.glEnableVertexAttribArray(pos)
    gl.glVertexAttribPointer(pos, 2, 0x1406, 0, 0, vertices)
    gl.glUniform2f(gl.glGetUniformLocation(program, b"uStep"), c.c_float(1/width), c.c_float(1/height))
    # Samplers use unit zero. The prior frame equals the current one in this static fixture.
    for key in (b"uTex", b"uPrev"):
        gl.glUniform1i(gl.glGetUniformLocation(program, key), 0)
    return program, vertices  # Keep client-side vertex storage alive through the draws.


def draw(handle, level, spatial, weight):
    program, _ = handle
    gl.glUseProgram(program)
    for key, value in ((b"uLevel", level), (b"uSpatial", spatial), (b"uModel", weight),
                       (b"uPhase", .25), (b"uSharp", .24), (b"uDnr", .10)):
        gl.glUniform1f(gl.glGetUniformLocation(program, key), c.c_float(value))
    gl.glDrawArrays(5, 0, 4)
    result = (c.c_ubyte * (4 * width * height))()
    gl.glReadPixels(0, 0, width, height, 0x1908, 0x1401, result)
    mesa.require(gl.glGetError() == 0, "GLES draw failed")
    return bytes(result)


def verify(old, new):
    pixels = pattern()
    gl.glDisable(0x0BD0)
    gl.glViewport(0, 0, width, height)
    tex = c.c_uint()
    gl.glGenTextures(1, c.byref(tex))
    gl.glBindTexture(0x0DE1, tex)
    for param, value in ((0x2800, 0x2601), (0x2801, 0x2601),
                         (0x2802, 0x812F), (0x2803, 0x812F)):
        gl.glTexParameteri(0x0DE1, param, value)
    gl.glTexImage2D(0x0DE1, 0, 0x1908, width, height, 0, 0x1908, 0x1401, pixels)
    base, candidate = prepare(old), prepare(new)
    mesa.require(gl.glGetUniformLocation(candidate[0], b"uModel") >= 0, "Inactive model uniform")
    for level in range(-7, 3):
        for spatial in (0, .2):
            before = draw(base, level, spatial, 0)
            off = draw(candidate, level, spatial, 0)
            on = draw(candidate, level, spatial, 1)
            at = f"level={level}, spatial={spatial}"
            mesa.require(before == off, f"Baseline mismatch at {at}")
            if level in (-1, 0):
                mesa.require(before == on, f"FIT changed at {at}")
            mesa.require(before[3::4] == on[3::4], f"Alpha changed at {at}")
            for row in range(height):
                start = row * width * 4
                protected = slice(start, start + 4 * 2878)
                mesa.require(before[protected] == on[protected], f"Edge, color or flat field changed at {at}")
            if spatial == 0 and level == -7:
                for gain in (.6, .8):
                    applied = draw(candidate, level, spatial, gain)
                    changed = sum(a != b for a, b in zip(before[::4], applied[::4]))
                    mesa.require(changed > 0, "No measurable VPP correction at FIT -7")
                    for y in range(height):
                        start = 4 * width * y
                        area = slice(start, start + 4 * 2878)
                        mesa.require(before[area] == applied[area], "Protected patch changed")
                    print(f"{at} gain={gain} changed pixels={changed}")
            if spatial == .2 and level in (-4, 1):
                errors = [0, 0]
                for y in range(1, height - 1):
                    for x in range(2882, width - 1):
                        p = 4 * (y * width + x)
                        neighbors = [pixels[p + offset] for offset in (0, -4, 4, -4*width, 4*width)]
                        mesa.require(min(neighbors) <= on[p] <= max(neighbors), f"Overshoot at {at}")
                        mesa.require(on[p] == on[p+1] == on[p+2], f"Chroma shift at {at}")
                        for i, out in enumerate((before, on)):
                            errors[i] += (out[p] - 128) ** 2
                mesa.require(0 < errors[1] < errors[0], f"Noise check failed at {at}")
                print(f"{at} synthetic noise squared error {errors[0]} -> {errors[1]}")
    print(f"PASS {width}x{height} baseline, FIT, alpha, edges, color, noise and bounds")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    old, new = args.original.read_bytes(), args.candidate.read_bytes()
    mesa.require(new == adapt(old), "Unexpected shader source")
    dpy, pbuffer, ctx = mesa.setup()
    try:
        verify(old, new)
    finally:
        mesa.egl.eglMakeCurrent(dpy, None, None, None)
        mesa.egl.eglDestroySurface(dpy, pbuffer)
        mesa.egl.eglDestroyContext(dpy, ctx)
        mesa.egl.eglTerminate(dpy)

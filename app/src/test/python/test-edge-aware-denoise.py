"""Render the production GLSL offscreen with Python 3 and Mesa EGL/GLES2 on Linux.

Run with python3 app/src/test/python/test-edge-aware-denoise.py. This exercises the
shader, not Android's decoder, the hardware composer, or the physical display.
"""
import ctypes as c
import os
import random
import re
from pathlib import Path

os.environ.setdefault("EGL_PLATFORM", "surfaceless")
os.environ.setdefault("LIBGL_ALWAYS_SOFTWARE", "1")
egl = c.CDLL("libEGL.so.1")
gl = c.CDLL("libGLESv2.so.2")
width, height = 3840, 16
source = (Path(__file__).resolve().parents[2] /
          "main/kotlin/com/hfrc/ottnavigator/uhdextreme/uhd/vpp/EdgeAwareDenoise.kt").read_text()
shaders = dict(re.findall(r'const val (VERTEX|FRAGMENT) = """(.*?)"""', source, re.S))
ptr = c.c_void_p


def require(ok, message):
    if not ok:
        raise AssertionError(message)


def attributes(*values):
    return (c.c_int * (len(values) + 1))(*values, 0x3038)  # EGL_NONE


def setup():
    egl.eglGetDisplay.restype = egl.eglCreateContext.restype = egl.eglCreatePbufferSurface.restype = ptr
    display = ptr(egl.eglGetDisplay(None))
    require(egl.eglInitialize(display, None, None), "EGL initialization failed")
    config, count = ptr(), c.c_int()
    # RGBA8, pbuffer, ES2.
    attrs = attributes(0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3021, 8, 0x3033, 1, 0x3040, 4)
    require(egl.eglChooseConfig(display, attrs, c.byref(config), 1, c.byref(count))
            and count.value == 1, "No RGBA8 pbuffer configuration")
    surface = ptr(egl.eglCreatePbufferSurface(display, config, attributes(0x3057, width, 0x3056, height)))
    context = ptr(egl.eglCreateContext(display, config, None, attributes(0x3098, 2)))
    require(surface and context and egl.eglMakeCurrent(display, surface, surface, context),
            "Offscreen GLES2 context unavailable")
    return display, surface, context


def shader_program():
    program = gl.glCreateProgram()
    status, log = c.c_int(), c.create_string_buffer(4096)
    for name, kind in (("VERTEX", 0x8B31), ("FRAGMENT", 0x8B30)):
        shader = gl.glCreateShader(kind)
        text = c.c_char_p(shaders[name].encode())
        gl.glShaderSource(shader, 1, c.byref(text), None)
        gl.glCompileShader(shader)
        gl.glGetShaderiv(shader, 0x8B81, c.byref(status))
        gl.glGetShaderInfoLog(shader, len(log), None, log)
        require(status.value, f"{name}: {log.value}")
        gl.glAttachShader(program, shader)
        gl.glDeleteShader(shader)
    gl.glLinkProgram(program)
    gl.glGetProgramiv(program, 0x8B82, c.byref(status))
    gl.glGetProgramInfoLog(program, len(log), None, log)
    require(status.value, f"Link: {log.value}")
    return program


def render(pixels):
    program = shader_program()
    gl.glUseProgram(program)
    gl.glDisable(0x0BD0)  # Dithering would interfere with byte comparisons.
    gl.glViewport(0, 0, width, height)
    pos = gl.glGetAttribLocation(program, b"aPosition")
    vertices = (c.c_float * 8)(-1, -1, 1, -1, -1, 1, 1, 1)
    gl.glEnableVertexAttribArray(pos)
    gl.glVertexAttribPointer(pos, 2, 0x1406, 0, 0, vertices)
    gl.glUniform2f(gl.glGetUniformLocation(program, b"uTexel"),
                   c.c_float(1 / width), c.c_float(1 / height))
    gl.glUniform1i(gl.glGetUniformLocation(program, b"uImage"), 0)
    tex = c.c_uint()
    gl.glGenTextures(1, c.byref(tex))
    gl.glBindTexture(0x0DE1, tex)
    for param, value in ((0x2800, 0x2601), (0x2801, 0x2601),  # GL_LINEAR
                         (0x2802, 0x812F), (0x2803, 0x812F)):  # GL_CLAMP_TO_EDGE
        gl.glTexParameteri(0x0DE1, param, value)
    gl.glTexImage2D(0x0DE1, 0, 0x1908, width, height, 0, 0x1908, 0x1401, bytes(pixels))
    gl.glDrawArrays(5, 0, 4)
    result = (c.c_ubyte * len(pixels))()
    gl.glReadPixels(0, 0, width, height, 0x1908, 0x1401, result)
    require(gl.glGetError() == 0, "GLES rendering error")
    gl.glDeleteTextures(1, c.byref(tex))
    gl.glDeleteProgram(program)
    return bytes(result)


def verify():
    rng = random.Random(709)
    pixels = bytearray()
    for y in range(height):
        for x in range(width):
            if x < 960:  # Strong alternating edges.
                px = (255 * (x % 2),) * 3 + (255,)
            elif x < 1920:  # Nearly equal Y, distinct chroma.
                px = (128, 128, 128, 255) if x % 2 else (148, 122, 128, 255)
            elif x < 2880:
                px = (128 + (3 if (x + y) % 2 else -3),) * 3 + (255,)
            elif x < 3360:
                px = (76, 96, 101, 157)
            else:
                px = tuple(rng.randrange(256) for _ in range(4))
            pixels.extend(px)
    out = render(pixels)
    require(out[3::4] == pixels[3::4], "Alpha changed")
    for y in range(height):
        row = y * width * 4
        for start, end in ((0, 1920), (2880, width)):
            region = slice(row + 4 * start, row + 4 * end)
            require(out[region] == pixels[region], f"Edge, flat field or texture changed at row {y}")
        for x in range(1921, 2879):
            p = row + x * 4
            require(all(125 < a < 131 for a in out[p:p+3]), "Noise did not decrease")
    for y in range(1, height - 1):
        for x in range(1, width - 1):
            for k in range(3):
                p = (y * width + x) * 4 + k
                values = [pixels[p + offset] for offset in (0, -4, 4, -4 * width, 4 * width)]
                require(min(values) <= out[p] <= max(values), "Neighborhood overshoot")
    gl.glGetString.restype = c.c_char_p
    print(f"PASS {width}x{height}: luma, chroma, alpha, flat field, noise, texture, bounds."
          f" Renderer: {gl.glGetString(0x1F01).decode()}")


if __name__ == "__main__":
    dpy, pbuffer, ctx = setup()
    try:
        verify()
    finally:
        egl.eglMakeCurrent(dpy, None, None, None)
        egl.eglDestroySurface(dpy, pbuffer)
        egl.eglDestroyContext(dpy, ctx)
        egl.eglTerminate(dpy)

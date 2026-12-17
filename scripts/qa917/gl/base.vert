
            attribute vec2 aPosition;
            varying highp vec2 uv;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                uv = (aPosition + 1.0) * 0.5;
            }
        
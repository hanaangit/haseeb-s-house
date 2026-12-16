package com.example.game.render

import android.opengl.GLES20

class HouseShader {
    val programId: Int

    val aPosLoc: Int
    val aNormalLoc: Int
    val aUvLoc: Int
    val aColorLoc: Int
    val aAlphaLoc: Int

    val uMvpLoc: Int
    val uModelLoc: Int
    val uCameraPosLoc: Int
    val uFlashDirLoc: Int
    val uFlashOnLoc: Int
    val uDarkModeLoc: Int
    val uTimeLoc: Int
    val uTintLoc: Int
    val uTextureLoc: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        aPosLoc = GLES20.glGetAttribLocation(programId, "aPos")
        aNormalLoc = GLES20.glGetAttribLocation(programId, "aNormal")
        aUvLoc = GLES20.glGetAttribLocation(programId, "aUv")
        aColorLoc = GLES20.glGetAttribLocation(programId, "aColor")
        aAlphaLoc = GLES20.glGetAttribLocation(programId, "aAlpha")

        uMvpLoc = GLES20.glGetUniformLocation(programId, "uMvp")
        uModelLoc = GLES20.glGetUniformLocation(programId, "uModel")
        uCameraPosLoc = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uFlashDirLoc = GLES20.glGetUniformLocation(programId, "uFlashDir")
        uFlashOnLoc = GLES20.glGetUniformLocation(programId, "uFlashOn")
        uDarkModeLoc = GLES20.glGetUniformLocation(programId, "uDarkMode")
        uTimeLoc = GLES20.glGetUniformLocation(programId, "uTime")
        uTintLoc = GLES20.glGetUniformLocation(programId, "uTint")
        uTextureLoc = GLES20.glGetUniformLocation(programId, "uTexture")
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute vec3 aColor;
            attribute float aAlpha;

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;
            varying float vAlpha;

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                vUv = aUv;
                vColor = aColor;
                vAlpha = aAlpha;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec3 uCameraPos;
            uniform vec3 uFlashDir;
            uniform float uFlashOn;
            uniform float uDarkMode;
            uniform float uTime;
            uniform vec3 uTint;

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;
            varying float vAlpha;

            vec3 calcPointLight(vec3 lightPos, vec3 lightColor, float radius, vec3 n, vec3 pos, vec3 viewDir) {
                vec3 toLight = lightPos - pos;
                float distSq = dot(toLight, toLight);
                float radSq = radius * radius;
                if (distSq >= radSq) return vec3(0.0);
                float invD = inversesqrt(max(distSq, 0.0001));
                float d = distSq * invD;
                vec3 l = toLight * invD;
                float diff = max(dot(n, l), 0.16);
                vec3 h = normalize(l + viewDir);
                float nh = max(dot(n, h), 0.0);
                float nh2 = nh * nh;
                float nh4 = nh2 * nh2;
                float spec = (nh4 * nh4 * nh2) * 0.22;
                float att = 1.0 - (d / radius);
                att = att * att;
                return lightColor * (diff + spec) * att;
            }

            void main() {
                vec3 n = normalize(vNormal);
                vec3 texSample = texture2D(uTexture, vUv).rgb;
                vec3 baseColor = texSample * vColor * uTint;

                vec3 toFrag = vWorldPos - uCameraPos;
                float camDistSq = dot(toFrag, toFrag);
                float invCamDist = inversesqrt(max(camDistSq, 0.0001));
                float camDist = camDistSq * invCamDist;
                vec3 viewDir = -toFrag * invCamDist;

                // Animated flickering for candle/fireplace/bulb horror ambiance
                float fireFlicker = 0.88 + 0.12 * sin(uTime * 11.3) * cos(uTime * 6.7);
                float bulbFlicker = 0.94 + 0.06 * sin(uTime * 4.2 + 1.1);
                float cellarFlicker = (sin(uTime * 17.0) > 0.92) ? 0.55 : 0.95;

                vec3 brightAmbient = vec3(0.68, 0.66, 0.64)
                    + vec3(0.24) * max(dot(n, normalize(vec3(0.35, 0.88, 0.32))), 0.0);
                vec3 darkAmbient = vec3(0.24, 0.22, 0.20);
                vec3 lighting = mix(brightAmbient, darkAmbient, uDarkMode);

                // Subtle cool pale moonlight rim outside the manor for balcony & backyard pines
                float isOutdoor = clamp(
                    step(9.55, vWorldPos.z) + step(vWorldPos.z, -9.02) + step(11.55, abs(vWorldPos.x)),
                    0.0, 1.0
                );
                float moonDiff = max(dot(n, normalize(vec3(0.18, 0.65, 0.74))), 0.12);
                lighting += vec3(0.24, 0.30, 0.44) * moonDiff * isOutdoor;

                float lightScale = mix(0.45, 1.05, uDarkMode);
                // Foyer chandelier
                lighting += calcPointLight(vec3(0.0, 2.35, 5.7), vec3(0.94, 0.74, 0.45), 9.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker;
                // Living room flickering fireplace embers
                lighting += calcPointLight(vec3(-10.1, 0.65, 5.1), vec3(1.06, 0.50, 0.18), 8.5, n, vWorldPos, viewDir) * lightScale * fireFlicker;
                // Bathroom warm brass vanity sconce light (zero blue cast!)
                lighting += calcPointLight(vec3(-8.4, 2.25, -3.5), vec3(0.98, 0.84, 0.62), 8.2, n, vWorldPos, viewDir) * lightScale;
                // Kitchen warm pendant light
                lighting += calcPointLight(vec3(6.6, 2.55, 5.2), vec3(0.86, 0.80, 0.66), 8.5, n, vWorldPos, viewDir) * lightScale;
                // Study desk lamp
                lighting += calcPointLight(vec3(8.5, 1.45, -5.8), vec3(0.88, 0.72, 0.42), 6.8, n, vWorldPos, viewDir) * lightScale;
                // 2nd floor center hallway table lamp!
                lighting += calcPointLight(vec3(0.0, 4.18, 6.0), vec3(0.95, 0.74, 0.45), 9.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker;
                // Master bedroom bedside lamp
                lighting += calcPointLight(vec3(-10.8, 4.10, 4.1), vec3(0.88, 0.66, 0.40), 7.2, n, vWorldPos, viewDir) * lightScale;
                // Guest bedroom round table lamp
                lighting += calcPointLight(vec3(7.0, 4.15, 5.2), vec3(0.90, 0.70, 0.44), 7.2, n, vWorldPos, viewDir) * lightScale;
                // Dark Nursery faint nightlight & Attic Workshop warm bench lamp
                lighting += calcPointLight(vec3(-7.8, 5.10, -5.0), vec3(0.76, 0.56, 0.36), 6.8, n, vWorldPos, viewDir) * lightScale;
                lighting += calcPointLight(vec3(8.2, 5.15, -5.0), vec3(0.94, 0.78, 0.48), 7.5, n, vWorldPos, viewDir) * lightScale;
                // Basement flickering cold bulb
                lighting += calcPointLight(vec3(-1.5, -0.70, -2.5), vec3(0.62, 0.70, 0.84), 8.5, n, vWorldPos, viewDir) * lightScale * cellarFlicker;
                // Cool moonlight outside porch & balcony
                lighting += calcPointLight(vec3(0.0, 5.5, 13.5), vec3(0.55, 0.64, 0.85), 11.0, n, vWorldPos, viewDir) * lightScale;
                // Backyard garden post lantern, shed light, gate lantern & backyard moonlight
                lighting += calcPointLight(vec3(0.0, 2.35, -12.2), vec3(0.95, 0.72, 0.40), 12.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker;
                lighting += calcPointLight(vec3(-6.2, 2.15, -15.2), vec3(0.88, 0.68, 0.42), 8.0, n, vWorldPos, viewDir) * lightScale;
                lighting += calcPointLight(vec3(0.0, 2.20, -18.2), vec3(0.92, 0.70, 0.42), 8.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker;
                lighting += calcPointLight(vec3(2.0, 5.8, -15.5), vec3(0.55, 0.66, 0.88), 14.0, n, vWorldPos, viewDir) * lightScale;

                // Player torch spotlight only active in Dark Mode
                if (uDarkMode > 0.5 && uFlashOn > 0.5 && camDist < 16.5) {
                    vec3 fragDir = toFrag / max(camDist, 0.001);
                    float spotCos = dot(fragDir, normalize(uFlashDir));
                    float spotFactor = smoothstep(0.80, 0.96, spotCos);
                    float diff = max(dot(n, -fragDir), 0.28);
                    float rangeAtt = clamp(1.0 - camDist / 16.5, 0.0, 1.0);
                    lighting += vec3(1.12, 1.02, 0.86) * spotFactor * diff * rangeAtt * 1.18;
                }

                if (uDarkMode > 0.5) {
                    float nearGlow = clamp(1.0 - camDist / 3.2, 0.0, 1.0) * 0.26;
                    lighting += vec3(nearGlow);
                }

                // Preserve luminous moon & starlit night sky backdrop from fog washout
                float isSkyBackdrop = clamp(
                    step(29.8, abs(vWorldPos.z)) + step(28.8, abs(vWorldPos.x)),
                    0.0, 1.0
                );
                lighting = mix(lighting, vec3(0.95, 0.98, 1.08), isSkyBackdrop);

                vec3 litColor = baseColor * lighting;

                float fogDensity = mix(0.006, 0.026, uDarkMode);
                vec3 fogColor = mix(vec3(0.065, 0.080, 0.125), vec3(0.022, 0.026, 0.044), uDarkMode);
                float fogFactor = exp(-camDist * fogDensity);
                vec3 finalColor = mix(fogColor, litColor, max(clamp(fogFactor, 0.0, 1.0), isSkyBackdrop * 0.92));

                gl_FragColor = vec4(finalColor, clamp(vAlpha, 0.0, 1.0));
            }
        """
    }
}

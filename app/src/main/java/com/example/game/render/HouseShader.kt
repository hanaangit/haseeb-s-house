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
    val uTexMudLoc: Int
    val uTexGravelLoc: Int
    val uIsTerrainLoc: Int
    val uIsSkyLoc: Int
    val uEmissiveLoc: Int
    val uLightningLoc: Int
    val uLightPosRadLoc: Int
    val uLightColorLoc: Int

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
        uTexMudLoc = GLES20.glGetUniformLocation(programId, "uTexMud")
        uTexGravelLoc = GLES20.glGetUniformLocation(programId, "uTexGravel")
        uIsTerrainLoc = GLES20.glGetUniformLocation(programId, "uIsTerrain")
        uIsSkyLoc = GLES20.glGetUniformLocation(programId, "uIsSky")
        uEmissiveLoc = GLES20.glGetUniformLocation(programId, "uEmissive")
        uLightningLoc = GLES20.glGetUniformLocation(programId, "uLightning")
        uLightPosRadLoc = GLES20.glGetUniformLocation(programId, "uLightPosRad")
        uLightColorLoc = GLES20.glGetUniformLocation(programId, "uLightColor")
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        const val MAX_ACTIVE_LIGHTS = 6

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
            uniform sampler2D uTexMud;
            uniform sampler2D uTexGravel;
            uniform vec3 uCameraPos;
            uniform vec3 uFlashDir;
            uniform float uFlashOn;
            uniform float uDarkMode;
            uniform float uTime;
            uniform vec3 uTint;
            uniform float uIsTerrain;
            uniform float uIsSky;
            uniform float uEmissive;
            uniform float uLightning;
            uniform vec4 uLightPosRad[6];
            uniform vec4 uLightColor[6];

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;
            varying float vAlpha;

            vec3 calcPointLight(vec4 posRad, vec4 colSpec, vec3 n, vec3 pos, vec3 viewDir) {
                float radius = posRad.w;
                if (radius <= 0.01) return vec3(0.0);
                vec3 toLight = posRad.xyz - pos;
                float distSq = dot(toLight, toLight);
                float radSq = radius * radius;
                if (distSq >= radSq) return vec3(0.0);
                float invD = inversesqrt(max(distSq, 0.0001));
                float d = distSq * invD;
                vec3 l = toLight * invD;
                // True directional Lambertian contrast (no uniform floor washing out shadow sides)
                float diff = max(dot(n, l), 0.0);
                float att = 1.0 - (d / radius);
                att = att * att * (0.45 + 0.55 * att);
                vec3 h = normalize(l + viewDir);
                float nh = max(dot(n, h), 0.0);
                float nh2 = nh * nh;
                float nh4 = nh2 * nh2;
                float spec = (nh4 * nh4 * nh2) * colSpec.w;
                return colSpec.rgb * (diff + spec) * att;
            }

            void main() {
                vec3 n = normalize(vNormal);
                vec4 texSample4 = texture2D(uTexture, vUv);
                vec3 baseColor;
                if (uIsTerrain > 0.5) {
                    vec3 grassCol = texSample4.rgb * vec3(0.45, 0.57, 0.42) * vColor.r;
                    vec3 mudCol = texture2D(uTexMud, vUv * 1.15).rgb * vec3(0.74, 0.66, 0.58);
                    vec3 gravelCol = texture2D(uTexGravel, vUv * 1.25).rgb * vec3(0.88, 0.86, 0.84);
                    vec3 groundMix = mix(grassCol, mudCol, clamp(vColor.g, 0.0, 1.0));
                    groundMix = mix(groundMix, gravelCol, clamp(vColor.b, 0.0, 1.0));
                    baseColor = groundMix * uTint;
                } else {
                    baseColor = texSample4.rgb * vColor * uTint;
                }

                if (uIsSky > 0.5) {
                    // Luminous stormy sky dome & moon halo bypass fog washout and catch lightning pulses
                    float cloudShimmer = 0.94 + 0.06 * sin(uTime * 0.45 + vUv.x * 6.283);
                    vec3 stormBoost = vec3(0.48, 0.62, 0.96) * uLightning * 0.75;
                    vec3 skyFinal = baseColor * cloudShimmer + baseColor * stormBoost;
                    gl_FragColor = vec4(skyFinal, clamp(texSample4.a * vAlpha, 0.0, 1.0));
                    return;
                }

                vec3 toFrag = vWorldPos - uCameraPos;
                float camDistSq = dot(toFrag, toFrag);
                float invCamDist = inversesqrt(max(camDistSq, 0.0001));
                float camDist = camDistSq * invCamDist;
                vec3 viewDir = -toFrag * invCamDist;

                // Directional hemisphere bounce prevents bland flat shadows indoors
                float upMix = n.y * 0.5 + 0.5;
                vec3 brightShadow = mix(vec3(0.20, 0.20, 0.23), vec3(0.36, 0.35, 0.39), upMix);
                vec3 darkShadow = mix(vec3(0.045, 0.048, 0.062), vec3(0.090, 0.092, 0.112), upMix);
                vec3 lighting = mix(brightShadow, darkShadow, uDarkMode);

                // Deep moonlit storm directional rim + synced lightning flash outside the manor
                float isOutdoor = clamp(
                    step(9.45, vWorldPos.z) + step(vWorldPos.z, -8.95) + step(11.42, abs(vWorldPos.x)) + step(5.95, vWorldPos.y),
                    0.0, 1.0
                );
                float moonDiff = max(dot(n, normalize(vec3(0.24, 0.70, 0.67))), 0.0);
                vec3 moonAmbient = mix(vec3(0.11, 0.15, 0.24), vec3(0.06, 0.09, 0.16), uDarkMode);
                vec3 moonDirect = vec3(0.30, 0.39, 0.58) * moonDiff;
                vec3 lightningFill = vec3(0.45, 0.58, 0.92) * uLightning * (0.45 + 0.55 * max(n.y, 0.0));
                lighting += (moonAmbient + moonDirect + lightningFill) * isOutdoor;

                // Nearest-6 active manor point lights (packed & pre-flickered on CPU)
                lighting += calcPointLight(uLightPosRad[0], uLightColor[0], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[1], uLightColor[1], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[2], uLightColor[2], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[3], uLightColor[3], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[4], uLightColor[4], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[5], uLightColor[5], n, vWorldPos, viewDir);

                // Focused warm-tungsten player flashlight beam in Dark Mode
                if (uDarkMode > 0.5 && uFlashOn > 0.5 && camDist < 17.5) {
                    vec3 fragDir = toFrag * invCamDist;
                    float spotCos = dot(fragDir, normalize(uFlashDir));
                    float innerBeam = smoothstep(0.88, 0.975, spotCos);
                    float outerBeam = smoothstep(0.76, 0.92, spotCos) * 0.42;
                    float spotFactor = innerBeam + outerBeam;
                    float diff = max(dot(n, -fragDir), 0.14);
                    float rangeAtt = clamp(1.0 - camDist / 17.5, 0.0, 1.0);
                    lighting += vec3(1.18, 1.06, 0.84) * spotFactor * diff * rangeAtt * 1.10;
                }

                // Subtle close-range awareness fill in dark rooms without washing out contrast
                if (uDarkMode > 0.5) {
                    float nearGlow = clamp(1.0 - camDist / 2.6, 0.0, 1.0) * 0.10;
                    lighting += vec3(nearGlow);
                }

                vec3 litColor = baseColor * lighting + baseColor * uEmissive;

                float fogDensity = mix(0.010, 0.028, uDarkMode);
                vec3 fogColor = mix(vec3(0.045, 0.058, 0.095), vec3(0.016, 0.022, 0.038), uDarkMode)
                    + vec3(0.08, 0.11, 0.18) * uLightning;
                float fogFactor = clamp(exp(-camDist * fogDensity), 0.0, 1.0);
                vec3 finalColor = mix(fogColor, litColor, fogFactor);

                gl_FragColor = vec4(finalColor, clamp(texSample4.a * vAlpha, 0.0, 1.0));
            }
        """
    }
}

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
    val uLightningFlashLoc: Int
    val uZoneLights0Loc: Int
    val uZoneLights1Loc: Int
    val uEmissiveFxLoc: Int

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
        uLightningFlashLoc = GLES20.glGetUniformLocation(programId, "uLightningFlash")
        uZoneLights0Loc = GLES20.glGetUniformLocation(programId, "uZoneLights0")
        uZoneLights1Loc = GLES20.glGetUniformLocation(programId, "uZoneLights1")
        uEmissiveFxLoc = GLES20.glGetUniformLocation(programId, "uEmissiveFx")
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
            uniform float uLightningFlash;
            uniform vec4 uZoneLights0;
            uniform vec4 uZoneLights1;
            uniform float uEmissiveFx;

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
                float spec = (nh4 * nh4 * nh2) * 0.24;
                float att = 1.0 - (d / radius);
                att = att * att;
                return lightColor * (diff + spec) * att;
            }

            float getFragZonePower() {
                if (vWorldPos.y < -1.1) return uZoneLights1.z;
                if (vWorldPos.z < -9.02 || vWorldPos.z > 9.55) return uZoneLights1.w;
                if (vWorldPos.y >= 2.3) {
                    if (vWorldPos.x < -4.6) return uZoneLights1.x;
                    if (vWorldPos.x > 4.6) return uZoneLights1.y;
                    return uZoneLights0.w;
                }
                if (vWorldPos.x > 3.2) return uZoneLights0.y;
                if (vWorldPos.z < 1.2) return uZoneLights0.z;
                return uZoneLights0.x;
            }

            void main() {
                vec3 n = normalize(vNormal);
                vec3 texSample = texture2D(uTexture, vUv).rgb;
                vec3 baseColor = texSample * vColor * uTint;

                if (uEmissiveFx > 0.5) {
                    gl_FragColor = vec4(baseColor, clamp(vAlpha, 0.0, 1.0));
                    return;
                }

                vec3 toFrag = vWorldPos - uCameraPos;
                float camDistSq = dot(toFrag, toFrag);
                float invCamDist = inversesqrt(max(camDistSq, 0.0001));
                float camDist = camDistSq * invCamDist;
                vec3 viewDir = -toFrag * invCamDist;

                // Animated flickering for candle/fireplace/bulb horror ambiance
                float fireFlicker = 0.88 + 0.12 * sin(uTime * 11.3) * cos(uTime * 6.7);
                float bulbFlicker = 0.94 + 0.06 * sin(uTime * 4.2 + 1.1);
                float cellarFlicker = (sin(uTime * 17.0) > 0.92) ? 0.55 : 0.95;

                float isOutdoor = clamp(
                    step(9.55, vWorldPos.z) + step(vWorldPos.z, -9.02) + step(11.55, abs(vWorldPos.x)),
                    0.0, 1.0
                );
                float isSkyBackdrop = clamp(
                    step(29.8, abs(vWorldPos.z)) + step(28.8, abs(vWorldPos.x)),
                    0.0, 1.0
                );
                float zonePower = getFragZonePower();
                float indoorFactor = 1.0 - isOutdoor;

                vec3 brightAmbient = vec3(0.68, 0.66, 0.64)
                    + vec3(0.24) * max(dot(n, normalize(vec3(0.35, 0.88, 0.32))), 0.0);
                brightAmbient *= mix(1.0, mix(0.28, 1.0, zonePower), indoorFactor);
                vec3 darkAmbient = vec3(0.24, 0.22, 0.20) * mix(1.0, mix(0.32, 1.0, zonePower), indoorFactor);
                vec3 lighting = mix(brightAmbient, darkAmbient, uDarkMode);

                // Cool pale moonlight rim + storm lightning flashes outside and bleeding near manor windows
                float moonDiff = max(dot(n, normalize(vec3(0.18, 0.65, 0.74))), 0.12);
                lighting += vec3(0.24, 0.30, 0.44) * moonDiff * isOutdoor;

                float fresnelRim = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0);
                lighting += vec3(0.10, 0.12, 0.16) * fresnelRim * mix(0.45, 0.95, uDarkMode);

                if (uLightningFlash > 0.005) {
                    float windowBleed = clamp(
                        step(6.6, vWorldPos.z) + step(vWorldPos.z, -6.6) + step(8.6, abs(vWorldPos.x)),
                        0.0, 1.0
                    ) * step(-1.0, vWorldPos.y);
                    float stormDiff = 0.52 + 0.48 * max(dot(n, normalize(vec3(-0.22, 0.84, 0.48))), 0.0);
                    lighting += vec3(0.70, 0.84, 1.15) * uLightningFlash * stormDiff * (isOutdoor * 0.95 + windowBleed * 0.28);
                }

                float lightScale = mix(0.45, 1.05, uDarkMode);
                float z0 = uZoneLights0.x;
                float z1 = uZoneLights0.y;
                float z2 = uZoneLights0.z;
                float z3 = uZoneLights0.w;
                float z4 = uZoneLights1.x;
                float z5 = uZoneLights1.y;
                float z6 = uZoneLights1.z;
                float z7 = uZoneLights1.w;

                // Foyer chandelier & living room hearth (hearth embers keep faint glow during blackout)
                lighting += calcPointLight(vec3(0.0, 2.35, 5.7), vec3(0.94, 0.74, 0.45), 9.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker * z0;
                lighting += calcPointLight(vec3(-10.1, 0.65, 5.1), vec3(1.06, 0.50, 0.18), 8.5, n, vWorldPos, viewDir) * lightScale * fireFlicker * (0.35 + 0.65 * z0);
                // Bathroom vanity sconce & North Hall
                lighting += calcPointLight(vec3(-8.4, 2.25, -3.5), vec3(0.98, 0.84, 0.62), 8.2, n, vWorldPos, viewDir) * lightScale * z2;
                // Kitchen pendant & Study desk lamp
                lighting += calcPointLight(vec3(6.6, 2.55, 5.2), vec3(0.86, 0.80, 0.66), 8.5, n, vWorldPos, viewDir) * lightScale * z1;
                lighting += calcPointLight(vec3(8.5, 1.45, -5.8), vec3(0.88, 0.72, 0.42), 6.8, n, vWorldPos, viewDir) * lightScale * z1;
                // 2nd floor center hallway lamp
                lighting += calcPointLight(vec3(0.0, 4.18, 6.0), vec3(0.95, 0.74, 0.45), 9.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker * z3;
                // Master bedroom & Dark Nursery
                lighting += calcPointLight(vec3(-10.8, 4.10, 4.1), vec3(0.88, 0.66, 0.40), 7.2, n, vWorldPos, viewDir) * lightScale * z4;
                lighting += calcPointLight(vec3(-7.8, 5.10, -5.0), vec3(0.76, 0.56, 0.36), 6.8, n, vWorldPos, viewDir) * lightScale * z4;
                // Guest bedroom & Attic Workshop
                lighting += calcPointLight(vec3(7.0, 4.15, 5.2), vec3(0.90, 0.70, 0.44), 7.2, n, vWorldPos, viewDir) * lightScale * z5;
                lighting += calcPointLight(vec3(8.2, 5.15, -5.0), vec3(0.94, 0.78, 0.48), 7.5, n, vWorldPos, viewDir) * lightScale * z5;
                // Basement cold bulb
                lighting += calcPointLight(vec3(-1.5, -0.70, -2.5), vec3(0.62, 0.70, 0.84), 8.5, n, vWorldPos, viewDir) * lightScale * cellarFlicker * z6;
                // Moonlight outside porch & balcony (always active)
                lighting += calcPointLight(vec3(0.0, 5.5, 13.5), vec3(0.55, 0.64, 0.85), 11.0, n, vWorldPos, viewDir) * lightScale;
                // Backyard garden post lantern, shed light, gate lantern (z7) & backyard moonlight (always active)
                lighting += calcPointLight(vec3(0.0, 2.35, -12.2), vec3(0.95, 0.72, 0.40), 12.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker * z7;
                lighting += calcPointLight(vec3(-6.2, 2.15, -15.2), vec3(0.88, 0.68, 0.42), 8.0, n, vWorldPos, viewDir) * lightScale * z7;
                lighting += calcPointLight(vec3(0.0, 2.20, -18.2), vec3(0.92, 0.70, 0.42), 8.5, n, vWorldPos, viewDir) * lightScale * bulbFlicker * z7;
                lighting += calcPointLight(vec3(2.0, 5.8, -15.5), vec3(0.55, 0.66, 0.88), 14.0, n, vWorldPos, viewDir) * lightScale;

                // Dual-cone flashlight spotlight (works strongly in Dark Mode & dimly cuts through blackouts in Bright Mode)
                if (uFlashOn > 0.5 && camDist < 17.0) {
                    vec3 fragDir = toFrag / max(camDist, 0.001);
                    float spotCos = dot(fragDir, normalize(uFlashDir));
                    float spotOuter = smoothstep(0.76, 0.92, spotCos);
                    float spotCore = smoothstep(0.92, 0.985, spotCos);
                    float diff = max(dot(n, -fragDir), 0.28);
                    float rangeAtt = clamp(1.0 - camDist / 17.0, 0.0, 1.0);
                    float torchPower = mix(0.65, 1.24, uDarkMode);
                    lighting += (vec3(1.08, 0.98, 0.82) * spotOuter + vec3(0.32, 0.30, 0.24) * spotCore) * diff * rangeAtt * torchPower;
                }

                if (uDarkMode > 0.5) {
                    float nearGlow = clamp(1.0 - camDist / 3.2, 0.0, 1.0) * 0.24;
                    lighting += vec3(nearGlow);
                } else if (zonePower < 0.5 && indoorFactor > 0.5) {
                    float nearGlow = clamp(1.0 - camDist / 3.0, 0.0, 1.0) * 0.16;
                    lighting += vec3(nearGlow);
                }

                // Preserve luminous moon & starlit night sky backdrop + storm sky flash
                vec3 skyLighting = vec3(0.95, 0.98, 1.08) + vec3(0.45, 0.58, 0.85) * uLightningFlash;
                lighting = mix(lighting, skyLighting, isSkyBackdrop);

                vec3 litColor = baseColor * lighting;

                float fogDensity = mix(0.006, 0.026, uDarkMode);
                vec3 fogColor = mix(vec3(0.065, 0.080, 0.125), vec3(0.022, 0.026, 0.044), uDarkMode)
                    + vec3(0.12, 0.16, 0.24) * uLightningFlash;
                float fogFactor = exp(-camDist * fogDensity);
                vec3 finalColor = mix(fogColor, litColor, max(clamp(fogFactor, 0.0, 1.0), isSkyBackdrop * 0.92));

                gl_FragColor = vec4(finalColor, clamp(vAlpha, 0.0, 1.0));
            }
        """
    }
}

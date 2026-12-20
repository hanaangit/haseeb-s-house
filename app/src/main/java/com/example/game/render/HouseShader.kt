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
    val uPickupGlowLoc: Int
    val uLightPosRadLoc: Int
    val uLightColorLoc: Int
    val uLightBoundsMinLoc: Int
    val uLightBoundsMaxLoc: Int
    val uActiveLightCountLoc: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                android.util.Log.e("HouseShader", "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
            }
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
        uPickupGlowLoc = GLES20.glGetUniformLocation(programId, "uPickupGlow")
        uLightPosRadLoc = GLES20.glGetUniformLocation(programId, "uLightPosRad")
        uLightColorLoc = GLES20.glGetUniformLocation(programId, "uLightColor")
        uLightBoundsMinLoc = GLES20.glGetUniformLocation(programId, "uLightBoundsMin")
        uLightBoundsMaxLoc = GLES20.glGetUniformLocation(programId, "uLightBoundsMax")
        uActiveLightCountLoc = GLES20.glGetUniformLocation(programId, "uActiveLightCount")
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            android.util.Log.e("HouseShader", "Shader compile ($type) failed: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    companion object {
        const val MAX_ACTIVE_LIGHTS = 8

        internal const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform mediump float uDarkMode;
            uniform int uActiveLightCount;
            uniform vec4 uLightPosRad[8];
            uniform vec4 uLightColor[8];
            uniform vec4 uLightBoundsMin[8];
            uniform vec4 uLightBoundsMax[8];

            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute vec3 aColor;
            attribute float aAlpha;

            varying vec3 vWorldPos;
            varying vec3 vLocalPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;
            varying float vAlpha;
            varying vec3 vLight;

            const vec3 V_MOON_DIR = vec3(0.1404, 0.3611, 0.9220);

            vec3 calcVertexPointLight(
                vec4 posRadSq,
                vec4 colSpec,
                vec4 bMinInvRad,
                vec3 bMax,
                vec3 n,
                vec3 pos
            ) {
                vec3 toLight = posRadSq.xyz - pos;
                float distSq = dot(toLight, toLight);
                if (distSq >= posRadSq.w) return vec3(0.0);

                // Strict interior room bounds (small 0.015m tolerance for vertices lying flush on inner faces) — zero wall bleed!
                vec3 eLo = clamp((pos - bMinInvRad.xyz + 0.015) * 40.0, 0.0, 1.0);
                vec3 eHi = clamp((bMax - pos + 0.015) * 40.0, 0.0, 1.0);
                float roomMask = eLo.x * eLo.y * eLo.z * eHi.x * eHi.y * eHi.z;
                if (roomMask <= 0.001) return vec3(0.0);

                float invD = inversesqrt(max(distSq, 0.0001));
                float d = distSq * invD;
                vec3 l = toLight * invD;

                float nDotL = dot(n, l);
                float directDiff = max(nDotL, 0.0);
                float wrapBounce = clamp(nDotL * 0.35 + 0.35, 0.0, 0.45) * 0.28;
                float diff = directDiff * 0.90 + wrapBounce;

                float att = 1.0 - (d * bMinInvRad.w);
                att = att * att * (0.38 + 0.62 * att);

                return colSpec.rgb * (diff * att * roomMask);
            }

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vec3 pos = worldPos.xyz;
                vec3 n = normalize(mat3(uModel) * aNormal);
                vWorldPos = pos;
                vLocalPos = aPos;
                vNormal = n;
                vUv = aUv;
                vColor = aColor;
                vAlpha = aAlpha;

                if (uDarkMode < 0.5) {
                    float upMix = n.y * 0.5 + 0.5;
                    vec3 lgt = mix(vec3(0.24, 0.25, 0.29), vec3(0.42, 0.41, 0.46), upMix);

                    float outSideX = clamp((abs(pos.x) - 11.42) * 5.0, 0.0, 1.0);
                    float outFrontZ = clamp((pos.z - 9.44) * 5.0, 0.0, 1.0);
                    float outBackZ = clamp((-8.94 - pos.z) * 5.0, 0.0, 1.0);
                    float outRoofY = clamp((pos.y - 6.08) * 5.55, 0.0, 1.0);
                    float isOutdoor = max(max(outSideX, outFrontZ), max(outBackZ, outRoofY));
                    if (isOutdoor > 0.001) {
                        float moonDiff = max(dot(n, V_MOON_DIR), 0.0);
                        lgt += (vec3(0.11, 0.15, 0.24) + vec3(0.30, 0.39, 0.58) * moonDiff) * isOutdoor;
                    }

                    for (int i = 0; i < 8; i++) {
                        if (i >= uActiveLightCount) break;
                        lgt += calcVertexPointLight(
                            uLightPosRad[i],
                            uLightColor[i],
                            uLightBoundsMin[i],
                            uLightBoundsMax[i].xyz,
                            n,
                            pos
                        );
                    }
                    vLight = lgt;
                } else {
                    vLight = vec3(0.008, 0.009, 0.014);
                }

                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        internal const val FRAGMENT_SHADER = """
            precision mediump float;
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            #define POS_HP highp
            #else
            #define POS_HP mediump
            #endif
            uniform sampler2D uTexture;
            uniform sampler2D uTexMud;
            uniform sampler2D uTexGravel;
            uniform POS_HP vec3 uCameraPos;
            uniform vec3 uFlashDir;
            uniform float uFlashOn;
            uniform float uDarkMode;
            uniform POS_HP float uTime;
            uniform vec3 uTint;
            uniform float uIsTerrain;
            uniform float uIsSky;
            uniform float uEmissive;
            uniform float uPickupGlow;

            varying POS_HP vec3 vWorldPos;
            varying POS_HP vec3 vLocalPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;
            varying float vAlpha;
            varying vec3 vLight;

            const vec3 MOON_DIR = vec3(0.1404, 0.3611, 0.9220);

            float hash21(vec2 p) {
                vec2 q = fract(p * vec2(123.34, 456.21));
                q += dot(q, q + 45.32);
                return fract(q.x * q.y);
            }

            float vnoise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                float a = hash21(i);
                float b = hash21(i + vec2(1.0, 0.0));
                float c = hash21(i + vec2(0.0, 1.0));
                float d = hash21(i + vec2(1.0, 1.0));
                return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
            }

            vec3 renderRealisticNightSky(vec3 dir) {
                float elev = clamp(dir.y, -0.15, 1.0);
                // Natural clear-night atmospheric Rayleigh gradient: dark indigo horizon -> deep obsidian zenith
                vec3 horizonCol = vec3(0.070, 0.098, 0.165);
                vec3 midSkyCol = vec3(0.028, 0.044, 0.088);
                vec3 zenithCol = vec3(0.008, 0.014, 0.032);
                vec3 col = mix(horizonCol, midSkyCol, smoothstep(-0.02, 0.24, elev));
                col = mix(col, zenithCol, smoothstep(0.20, 0.80, elev));

                // Subtle cube-projected sky coordinates avoid dome seams or zenith UV pinching
                vec3 ad = abs(dir);
                vec2 skyUv = (ad.y > ad.x && ad.y > ad.z)
                    ? dir.xz / max(ad.y, 0.15)
                    : ((ad.x > ad.z) ? dir.zy / max(ad.x, 0.15) : dir.xy / max(ad.z, 0.15));

                // High-altitude thin drifting moonlit clouds
                float horizonVis = smoothstep(0.02, 0.26, elev);
                if (elev > 0.02) {
                    vec2 cloudProj = dir.xz / (elev + 0.22);
                    vec2 drift = vec2(uTime * 0.012, uTime * 0.005);
                    float c1 = vnoise(cloudProj * 1.45 + drift);
                    float c2 = vnoise(cloudProj * 3.10 - drift * 0.7);
                    float wisp = smoothstep(0.56, 0.88, c1 * 0.68 + c2 * 0.32) * horizonVis;
                    col = mix(col, vec3(0.11, 0.15, 0.24), wisp * 0.42);

                    // Crisp pinpoint starfield gated above horizon
                    vec2 starGrid = skyUv * 84.0;
                    vec2 starCell = floor(starGrid);
                    vec2 starSub = fract(starGrid) - 0.5;
                    float rnd = hash21(starCell);
                    if (rnd > 0.968) {
                        vec2 starJitter = vec2(hash21(starCell + 13.7), hash21(starCell + 29.3)) - 0.5;
                        float distToStar = length(starSub - starJitter * 0.55);
                        float starSpot = smoothstep(0.14, 0.015, distToStar);
                        float twinkle = 0.72 + 0.28 * sin(uTime * (1.8 + rnd * 3.0) + rnd * 40.0);
                        float starTint = hash21(starCell + 71.1);
                        vec3 starCol = mix(vec3(0.84, 0.90, 1.0), vec3(1.0, 0.94, 0.84), starTint);
                        col += starCol * starSpot * twinkle * horizonVis * (1.0 - wisp * 0.75) * 0.85;
                    }
                }

                // Crisp natural pale full moon + soft atmospheric halo
                float mDot = max(dot(dir, MOON_DIR), 0.0);
                float moonDisc = smoothstep(0.99855, 0.99895, mDot);
                float maria = vnoise(dir.xy * 42.0) * 0.12;
                vec3 moonSurface = vec3(0.96, 0.95, 0.89) * (1.0 - maria);
                float innerHalo = pow(mDot, 70.0) * 0.36;
                float outerGlow = pow(mDot, 10.0) * 0.11;
                col += vec3(0.32, 0.42, 0.62) * outerGlow + vec3(0.68, 0.76, 0.92) * innerHalo;
                col = mix(col, moonSurface, moonDisc);

                // Ground mist band smoothly meeting distant forest horizon
                col = mix(vec3(0.036, 0.050, 0.088), col, smoothstep(-0.08, 0.10, elev));
                if (uDarkMode > 0.5) {
                    col *= 0.30;
                }
                return col;
            }

            void main() {
                POS_HP vec3 toFrag = vWorldPos - uCameraPos;
                POS_HP float camDistSq = dot(toFrag, toFrag);
                float invCamDist = inversesqrt(max(float(camDistSq), 0.0001));
                float camDist = float(camDistSq) * invCamDist;
                vec3 fragDir = vec3(toFrag) * invCamDist;

                if (uIsSky > 0.5) {
                    gl_FragColor = vec4(renderRealisticNightSky(fragDir), 1.0);
                    return;
                }

                vec3 viewDir = -fragDir;
                vec3 n = normalize(vNormal);
                vec4 texSample4 = texture2D(uTexture, vUv);
                vec3 baseColor;
                float wearMask = 0.0;

                if (uIsTerrain > 0.5) {
                    vec3 grassCol = texSample4.rgb * vec3(0.45, 0.57, 0.42) * vColor.r;
                    vec3 mudCol = texture2D(uTexMud, vUv * 1.15).rgb * vec3(0.74, 0.66, 0.58);
                    vec3 gravelCol = texture2D(uTexGravel, vUv * 1.25).rgb * vec3(0.88, 0.86, 0.84);
                    vec3 groundMix = mix(grassCol, mudCol, clamp(vColor.g, 0.0, 1.0));
                    groundMix = mix(groundMix, gravelCol, clamp(vColor.b, 0.0, 1.0));
                    float slopeAo = mix(0.84, 1.0, clamp(n.y, 0.0, 1.0));
                    baseColor = groundMix * uTint * slopeAo;
                } else {
                    baseColor = texSample4.rgb * vColor * uTint;
                    if (uEmissive < 0.05) {
                        // 1. Micro-crevice AO from dark mortar/grain/plank seams
                        float texLum = dot(texSample4.rgb, vec3(0.299, 0.587, 0.114));
                        float microGroove = smoothstep(0.42, 0.12, texLum);
                        float microAo = mix(1.0, 0.80, microGroove * (0.65 + 0.35 * (1.0 - max(n.y, 0.0))));

                        // 2. Underside bounce occlusion (works in both Light & Dark Mode)
                        float undersideAo = mix(0.85, 1.0, clamp(n.y * 0.5 + 0.5, 0.0, 1.0));

                        // 3. Per-pixel architectural floor & ceiling contact AO on vertical surfaces
                        float contactAo = 1.0;
                        float vertWeight = smoothstep(0.78, 0.30, abs(n.y));
                        if (vertWeight > 0.01) {
                            float inHouse = step(abs(vWorldPos.x), 11.68) * step(-9.22, vWorldPos.z) * step(vWorldPos.z, 9.72);
                            float inShed = step(-10.58, vWorldPos.x) * step(vWorldPos.x, -6.02) * step(-17.48, vWorldPos.z) * step(vWorldPos.z, -11.95);
                            if (inHouse > 0.5 || inShed > 0.5) {
                                float wy = float(vWorldPos.y);
                                float dFloor = (wy < -0.15) ? (wy + 3.0) : ((wy < 2.90) ? wy : (wy - 3.0));
                                float dCeil = (wy < -0.15) ? (-0.22 - wy) : ((wy < 2.90) ? (2.78 - wy) : (6.03 - wy));
                                float fOcc = (dFloor >= -0.02 && dFloor < 0.32) ? (1.0 - 0.28 * smoothstep(0.30, 0.0, max(dFloor, 0.0))) : 1.0;
                                float cOcc = (dCeil >= -0.02 && dCeil < 0.24) ? (1.0 - 0.22 * smoothstep(0.22, 0.0, max(dCeil, 0.0))) : 1.0;
                                contactAo = mix(1.0, fOcc * cOcc, vertWeight);
                            }
                        }

                        baseColor *= microAo * undersideAo * contactAo;

                        // 4. Object-locked bevel & corner edge wear (no swimming on moving doors/items/Haseeb)
                        vec3 absN = abs(n);
                        float bevelEdge = clamp((absN.x + absN.y + absN.z - 1.07) * 2.4, 0.0, 1.0);
                        if (bevelEdge > 0.01) {
                            vec2 localUvMix = vec2(vLocalPos.xz) * 6.8 + vec2(vLocalPos.xy) * 5.2 + vUv * 3.7;
                            float wearN1 = vnoise(localUvMix);
                            float wearN2 = vnoise(vec2(vLocalPos.yz) * 18.5 + vUv * 10.7);
                            float wearPat = smoothstep(0.25, 0.78, wearN1 * 0.65 + wearN2 * 0.35);
                            wearMask = bevelEdge * wearPat;
                            vec3 wornAlbedo = max(baseColor * 1.24 + vec3(0.055, 0.050, 0.042), vec3(0.18, 0.16, 0.14));
                            baseColor = mix(baseColor, wornAlbedo, wearMask * 0.56);
                        }
                    }
                }

                vec3 lighting;
                float flashSpot = 0.0;
                if (uDarkMode < 0.5) {
                    lighting = vLight;
                } else {
                    // Pitch-dark mode: remove all house/moon lighting — ONLY the flashlight illuminates
                    lighting = vec3(0.008, 0.009, 0.014);
                    if (uFlashOn > 0.5 && camDist < 20.0) {
                        float spotCos = dot(fragDir, uFlashDir);
                        float innerBeam = smoothstep(0.88, 0.975, spotCos);
                        float outerBeam = smoothstep(0.68, 0.91, spotCos) * 0.50;
                        float spotFactor = innerBeam + outerBeam;
                        float diff = max(dot(n, -fragDir), 0.18);
                        float rangeAtt = clamp(1.0 - camDist / 20.0, 0.0, 1.0);
                        rangeAtt = rangeAtt * (0.35 + 0.65 * rangeAtt);
                        flashSpot = clamp(spotFactor * rangeAtt * 1.45, 0.0, 1.0);
                        lighting += vec3(1.24, 1.12, 0.90) * spotFactor * diff * rangeAtt * 1.18;
                    }
                }

                vec3 litColor = baseColor * lighting + baseColor * uEmissive;

                // Subtle worn-bevel specular sheen under room lights or flashlight
                if (uIsTerrain < 0.5 && uEmissive < 0.05) {
                    if (uDarkMode < 0.5) {
                        vec3 halfDir = normalize(viewDir + normalize(vec3(0.22, 0.78, 0.35)));
                        float edgeSpec = pow(max(dot(n, halfDir), 0.0), 18.0) * (0.03 + 0.22 * wearMask);
                        litColor += lighting * (0.52 * edgeSpec);
                    } else if (flashSpot > 0.001) {
                        float ndvFlash = max(dot(n, viewDir), 0.0);
                        float edgeSpecDark = pow(ndvFlash, 14.0) * (0.04 + 0.28 * wearMask);
                        litColor += vec3(1.18, 1.06, 0.86) * (edgeSpecDark * flashSpot * 0.42);
                    }
                }

                if (uPickupGlow > 0.01) {
                    float ndv = abs(dot(n, viewDir));
                    float rim = smoothstep(0.10, 0.80, 1.0 - ndv);
                    float modeVis = (uDarkMode < 0.5) ? 0.52 : (flashSpot * 0.72);
                    float innerSheen = (uDarkMode < 0.5) ? 0.05 : (flashSpot * 0.07);
                    litColor += vec3(1.0, 0.88, 0.54) * ((rim * modeVis + innerSheen) * uPickupGlow);
                }

                float fogDensity = mix(0.010, 0.030, uDarkMode);
                vec3 fogColor = mix(vec3(0.045, 0.058, 0.095), vec3(0.007, 0.009, 0.014), uDarkMode);
                float fogFactor = clamp(exp(-camDist * fogDensity), 0.0, 1.0);
                vec3 finalColor = mix(fogColor, litColor, fogFactor);

                gl_FragColor = vec4(finalColor, clamp(texSample4.a * vAlpha, 0.0, 1.0));
            }
        """
    }
}

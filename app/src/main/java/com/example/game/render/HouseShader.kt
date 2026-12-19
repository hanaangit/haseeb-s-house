package com.example.game.render

import android.opengl.GLES20

class HouseShader {
    val programId: Int

    val aPosLoc: Int
    val aNormalLoc: Int
    val aUvLoc: Int
    val aColorLoc: Int
    val aAlphaLoc: Int
    val aBakedLightLoc: Int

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
    val uOutlineExtrudeLoc: Int
    val uIsWaterLoc: Int
    val uHighWaterLoc: Int
    val uUseBakedLightLoc: Int
    val uLightPosRadLoc: Int
    val uLightColorLoc: Int
    val uLightBoundsMinLoc: Int
    val uLightBoundsMaxLoc: Int
    val uActiveLightCountLoc: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = if (vs != 0 && fs != 0) {
            val prog = GLES20.glCreateProgram()
            if (prog != 0) {
                GLES20.glAttachShader(prog, vs)
                GLES20.glAttachShader(prog, fs)
                GLES20.glLinkProgram(prog)
                val linkStatus = IntArray(1)
                GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
                if (linkStatus[0] == 0) {
                    android.util.Log.e("HouseShader", "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
                    GLES20.glDeleteProgram(prog)
                    0
                } else {
                    prog
                }
            } else {
                0
            }
        } else {
            0
        }
        if (vs != 0) GLES20.glDeleteShader(vs)
        if (fs != 0) GLES20.glDeleteShader(fs)

        aPosLoc = if (programId != 0) GLES20.glGetAttribLocation(programId, "aPos") else -1
        aNormalLoc = if (programId != 0) GLES20.glGetAttribLocation(programId, "aNormal") else -1
        aUvLoc = if (programId != 0) GLES20.glGetAttribLocation(programId, "aUv") else -1
        aColorLoc = if (programId != 0) GLES20.glGetAttribLocation(programId, "aColor") else -1
        aAlphaLoc = if (programId != 0) GLES20.glGetAttribLocation(programId, "aAlpha") else -1
        aBakedLightLoc = if (programId != 0) GLES20.glGetAttribLocation(programId, "aBakedLight") else -1

        uMvpLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uMvp") else -1
        uModelLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uModel") else -1
        uCameraPosLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uCameraPos") else -1
        uFlashDirLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uFlashDir") else -1
        uFlashOnLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uFlashOn") else -1
        uDarkModeLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uDarkMode") else -1
        uTimeLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uTime") else -1
        uTintLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uTint") else -1
        uTextureLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uTexture") else -1
        uTexMudLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uTexMud") else -1
        uTexGravelLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uTexGravel") else -1
        uIsTerrainLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uIsTerrain") else -1
        uIsSkyLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uIsSky") else -1
        uEmissiveLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uEmissive") else -1
        uPickupGlowLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uPickupGlow") else -1
        uOutlineExtrudeLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uOutlineExtrude") else -1
        uIsWaterLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uIsWater") else -1
        uHighWaterLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uHighWater") else -1
        uUseBakedLightLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uUseBakedLight") else -1
        uLightPosRadLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uLightPosRad") else -1
        uLightColorLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uLightColor") else -1
        uLightBoundsMinLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uLightBoundsMin") else -1
        uLightBoundsMaxLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uLightBoundsMax") else -1
        uActiveLightCountLoc = if (programId != 0) GLES20.glGetUniformLocation(programId, "uActiveLightCount") else -1
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            android.util.Log.e("HouseShader", "Shader compile ($type) failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        // Reduced from 8 -> 4: all 26 static manor lights are baked directly into static world vertices!
        // Dynamic lights only serve moving entities/doors/items/Haseeb with smooth cross-fade weights.
        const val MAX_ACTIVE_LIGHTS = 4

        private const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform mediump float uDarkMode;
            uniform mediump float uUseBakedLight;
            uniform float uOutlineExtrude;
            uniform int uActiveLightCount;
            uniform vec4 uLightPosRad[4];
            uniform vec4 uLightColor[4];
            uniform vec4 uLightBoundsMin[4];
            uniform vec4 uLightBoundsMax[4];

            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute vec3 aColor;
            attribute float aAlpha;
            attribute vec3 aBakedLight;

            varying vec3 vWorldPos;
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

                vec3 eLo = clamp((pos - bMinInvRad.xyz + 0.14) * 3.8, 0.0, 1.0);
                vec3 eHi = clamp((bMax - pos + 0.14) * 3.8, 0.0, 1.0);
                float roomMask = eLo.x * eLo.y * eLo.z * eHi.x * eHi.y * eHi.z;
                if (roomMask <= 0.002) return vec3(0.0);

                float invD = inversesqrt(max(distSq, 0.0001));
                float d = distSq * invD;
                vec3 l = toLight * invD;

                float nDotL = dot(n, l);
                float directDiff = max(nDotL, 0.0);
                float wrapBounce = clamp(nDotL * 0.35 + 0.35, 0.0, 0.45) * 0.30;
                float diff = directDiff * 0.88 + wrapBounce;

                float att = 1.0 - (d * bMinInvRad.w);
                att = att * att * (0.40 + 0.60 * att);

                return colSpec.rgb * (diff * att * roomMask);
            }

            void main() {
                vec3 localPos = aPos;
                if (uOutlineExtrude > 0.0001) {
                    float nLenSq = dot(aNormal, aNormal);
                    if (nLenSq > 0.0001) {
                        localPos += (aNormal * inversesqrt(nLenSq)) * uOutlineExtrude;
                    }
                }
                vec4 worldPos = uModel * vec4(localPos, 1.0);
                vec3 pos = worldPos.xyz;
                vec3 n = normalize(uModel[0].xyz * aNormal.x + uModel[1].xyz * aNormal.y + uModel[2].xyz * aNormal.z);
                vWorldPos = pos;
                vNormal = n;
                vUv = aUv;
                vColor = aColor;
                vAlpha = aAlpha;

                if (uDarkMode < 0.5) {
                    if (uUseBakedLight > 0.5) {
                        // Zero-cost baked static manor lightmap: all 26 room/stair/yard lights always on, zero pop-in!
                        vLight = aBakedLight;
                    } else {
                        float upMix = n.y * 0.5 + 0.5;
                        vec3 lgt = mix(vec3(0.24, 0.25, 0.28), vec3(0.41, 0.40, 0.44), upMix);

                        float outSideX = clamp((abs(pos.x) - 11.42) * 5.0, 0.0, 1.0);
                        float outFrontZ = clamp((pos.z - 9.44) * 5.0, 0.0, 1.0);
                        float outBackZ = clamp((-8.94 - pos.z) * 5.0, 0.0, 1.0);
                        float outRoofY = clamp((pos.y - 6.08) * 5.55, 0.0, 1.0);
                        float isOutdoor = max(max(outSideX, outFrontZ), max(outBackZ, outRoofY));
                        if (isOutdoor > 0.001) {
                            float moonDiff = max(dot(n, V_MOON_DIR), 0.0);
                            lgt += (vec3(0.11, 0.15, 0.24) + vec3(0.30, 0.39, 0.58) * moonDiff) * isOutdoor;
                        }

                        for (int i = 0; i < 4; i++) {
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
                    }
                } else {
                    vLight = vec3(0.008, 0.009, 0.014);
                }

                gl_Position = uMvp * vec4(localPos, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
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
            uniform float uTime;
            uniform vec3 uTint;
            uniform float uIsTerrain;
            uniform float uIsSky;
            uniform float uEmissive;
            uniform float uPickupGlow;
            uniform float uIsWater;
            uniform float uHighWater;

            varying POS_HP vec3 vWorldPos;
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
                vec3 horizonCol = vec3(0.070, 0.098, 0.165);
                vec3 midSkyCol = vec3(0.028, 0.044, 0.088);
                vec3 zenithCol = vec3(0.008, 0.014, 0.032);
                vec3 col = mix(horizonCol, midSkyCol, smoothstep(-0.02, 0.24, elev));
                col = mix(col, zenithCol, smoothstep(0.20, 0.80, elev));

                vec3 ad = abs(dir);
                vec2 skyUv = (ad.y > ad.x && ad.y > ad.z)
                    ? dir.xz / max(ad.y, 0.15)
                    : ((ad.x > ad.z) ? dir.zy / max(ad.x, 0.15) : dir.xy / max(ad.z, 0.15));

                float horizonVis = smoothstep(0.02, 0.26, elev);
                if (elev > 0.02) {
                    if (uHighWater > 0.5) {
                        vec2 cloudProj = dir.xz / (elev + 0.22);
                        vec2 drift = vec2(uTime * 0.012, uTime * 0.005);
                        float c1 = vnoise(cloudProj * 1.45 + drift);
                        col = mix(col, vec3(0.11, 0.15, 0.24), smoothstep(0.56, 0.88, c1) * horizonVis * 0.36);
                    }

                    vec2 starGrid = skyUv * 84.0;
                    vec2 starCell = floor(starGrid);
                    vec2 starSub = fract(starGrid) - 0.5;
                    float rnd = hash21(starCell);
                    if (rnd > 0.968) {
                        vec2 starJitter = vec2(hash21(starCell + 13.7), hash21(starCell + 29.3)) - 0.5;
                        float distToStar = length(starSub - starJitter * 0.55);
                        float starSpot = smoothstep(0.14, 0.015, distToStar);
                        float twinkle = 0.78 + 0.22 * sin(uTime * 2.0 + rnd * 40.0);
                        vec3 starCol = mix(vec3(0.84, 0.90, 1.0), vec3(1.0, 0.94, 0.84), hash21(starCell + 71.1));
                        col += starCol * starSpot * twinkle * horizonVis * 0.85;
                    }
                }

                float mDot = max(dot(dir, MOON_DIR), 0.0);
                float moonDisc = smoothstep(0.99855, 0.99895, mDot);
                float innerHalo = pow(mDot, 70.0) * 0.36;
                float outerGlow = pow(mDot, 10.0) * 0.11;
                col += vec3(0.32, 0.42, 0.62) * outerGlow + vec3(0.68, 0.76, 0.92) * innerHalo;
                col = mix(col, vec3(0.94, 0.93, 0.87), moonDisc);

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

                // Dedicated silhouette-only inverted-hull pickup outline pass (zero interior glow)
                if (uPickupGlow > 0.5) {
                    float flashMask = 0.0;
                    if (uDarkMode > 0.5) {
                        if (uFlashOn > 0.5 && camDist < 16.0) {
                            float spotCos = dot(fragDir, uFlashDir);
                            float innerBeam = smoothstep(0.88, 0.975, spotCos);
                            float outerBeam = smoothstep(0.68, 0.91, spotCos) * 0.55;
                            float rangeAtt = clamp(1.0 - camDist / 16.0, 0.0, 1.0);
                            flashMask = clamp((innerBeam + outerBeam) * rangeAtt * 1.45, 0.0, 1.0);
                        }
                    } else {
                        flashMask = 0.72;
                    }
                    if (flashMask <= 0.02) discard;
                    float fogDensityOut = mix(0.010, 0.030, uDarkMode);
                    float fogFactorOut = clamp(exp(-camDist * fogDensityOut), 0.0, 1.0);
                    gl_FragColor = vec4(vec3(1.0, 0.87, 0.46), flashMask * fogFactorOut * 0.92);
                    return;
                }

                vec2 sampleUv = vUv;
                if (uIsWater > 0.5) {
                    vec2 wp = vWorldPos.xz;
                    float r1 = sin(wp.x * 3.8 + uTime * 1.35 + wp.y * 2.1) * 0.028;
                    sampleUv = wp * 0.52 + vec2(r1 + uTime * 0.022, -uTime * 0.015);
                }

                vec4 texSample4 = texture2D(uTexture, sampleUv);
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

                if (uIsWater > 0.5) {
                    float waterLightMask = (uDarkMode < 0.5) ? 1.0 : (0.04 + flashSpot * 0.85);
                    if (uHighWater > 0.5) {
                        vec2 wp = vWorldPos.xz;
                        float wx = cos(wp.x * 5.2 + uTime * 1.65 + wp.y * 1.8) * 0.095;
                        float wz = sin(wp.y * 6.0 - uTime * 1.40 + wp.x * 2.4) * 0.095;
                        vec3 wn = normalize(vec3(wx, 1.0, wz));
                        float fresnel = pow(1.0 - clamp(dot(wn, viewDir), 0.0, 1.0), 3.0);
                        vec3 skyReflect = mix(vec3(0.05, 0.11, 0.19), vec3(0.18, 0.28, 0.44), fresnel);
                        vec3 moonHalf = normalize(MOON_DIR + viewDir);
                        float moonSpec = pow(max(dot(wn, moonHalf), 0.0), 48.0);
                        float causticGlint = texSample4.b * (sin(wp.x * 4.4 + wp.y * 3.2 - uTime * 1.8) * 0.5 + 0.5) * 0.22;
                        vec3 specCol = vec3(0.76, 0.88, 1.0) * (moonSpec * 0.72 + causticGlint);
                        litColor = mix(litColor, skyReflect * waterLightMask, 0.28 + fresnel * 0.42) + specCol * waterLightMask;
                    } else {
                        vec3 skyReflect = vec3(0.11, 0.18, 0.30);
                        litColor = mix(litColor, skyReflect * waterLightMask, 0.34);
                    }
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

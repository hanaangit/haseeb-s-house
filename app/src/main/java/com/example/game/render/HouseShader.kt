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
        const val MAX_ACTIVE_LIGHTS = 18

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
            uniform vec4 uLightPosRad[18];
            uniform vec4 uLightColor[18];

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;
            varying vec3 vColor;
            varying float vAlpha;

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

                // High-altitude thin drifting moonlit clouds (calm, non-stormy)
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
                vec3 moonDir = normalize(vec3(0.14, 0.36, 0.92));
                float mDot = max(dot(dir, moonDir), 0.0);
                float moonDisc = smoothstep(0.99855, 0.99895, mDot);
                float maria = vnoise(dir.xy * 42.0) * 0.12;
                vec3 moonSurface = vec3(0.96, 0.95, 0.89) * (1.0 - maria);
                float innerHalo = pow(mDot, 70.0) * 0.36;
                float outerGlow = pow(mDot, 10.0) * 0.11;
                col += vec3(0.32, 0.42, 0.62) * outerGlow + vec3(0.68, 0.76, 0.92) * innerHalo;
                col = mix(col, moonSurface, moonDisc);

                // Ground mist band smoothly meeting distant forest horizon
                col = mix(vec3(0.036, 0.050, 0.088), col, smoothstep(-0.08, 0.10, elev));
                return col;
            }

            float getFloorBand(float y) {
                if (y < -0.15) return 0.0;
                if (y < 2.90) return 1.0;
                return 2.0;
            }

            bool isIndoorPoint(vec3 p) {
                return abs(p.x) < 11.42 && p.z > -8.92 && p.z < 9.42;
            }

            bool isInStairwell(vec3 p) {
                bool foyerStair = (p.x > -2.95 && p.x < -1.05 && p.z > -1.75 && p.z < 3.15);
                bool cellarStair = (p.x > 1.05 && p.x < 3.00 && p.z > -6.20 && p.z < -0.85);
                return foyerStair || cellarStair;
            }

            vec3 calcPointLight(vec4 posRad, vec4 colSpec, vec3 n, vec3 pos, vec3 viewDir) {
                float radius = posRad.w;
                if (radius <= 0.01) return vec3(0.0);
                vec3 toLight = posRad.xyz - pos;
                float distSq = dot(toLight, toLight);
                float radSq = radius * radius;
                if (distSq >= radSq) return vec3(0.0);

                // Prevent indoor fixtures from bleeding straight through concrete/oak floor slabs
                if (isIndoorPoint(pos) && isIndoorPoint(posRad.xyz) && !isInStairwell(pos)) {
                    if (abs(getFloorBand(pos.y) - getFloorBand(posRad.y)) > 0.5) {
                        return vec3(0.0);
                    }
                }

                float invD = inversesqrt(max(distSq, 0.0001));
                float d = distSq * invD;
                vec3 l = toLight * invD;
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
                vec3 toFrag = vWorldPos - uCameraPos;
                float camDistSq = dot(toFrag, toFrag);
                float invCamDist = inversesqrt(max(camDistSq, 0.0001));
                float camDist = camDistSq * invCamDist;
                vec3 viewDir = -toFrag * invCamDist;

                if (uIsSky > 0.5) {
                    vec3 skyDir = normalize(toFrag);
                    gl_FragColor = vec4(renderRealisticNightSky(skyDir), 1.0);
                    return;
                }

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

                // Directional hemisphere bounce prevents bland flat shadows indoors
                float upMix = n.y * 0.5 + 0.5;
                vec3 brightShadow = mix(vec3(0.20, 0.20, 0.23), vec3(0.36, 0.35, 0.39), upMix);
                vec3 darkShadow = mix(vec3(0.045, 0.048, 0.062), vec3(0.090, 0.092, 0.112), upMix);
                vec3 lighting = mix(brightShadow, darkShadow, uDarkMode);

                // Calm moonlit rim & skylight outside the manor
                float isOutdoor = clamp(
                    step(9.45, vWorldPos.z) + step(vWorldPos.z, -8.95) + step(11.42, abs(vWorldPos.x)) + step(5.95, vWorldPos.y),
                    0.0, 1.0
                );
                float moonDiff = max(dot(n, normalize(vec3(0.14, 0.36, 0.92))), 0.0);
                vec3 moonAmbient = mix(vec3(0.11, 0.15, 0.24), vec3(0.06, 0.09, 0.16), uDarkMode);
                vec3 moonDirect = vec3(0.30, 0.39, 0.58) * moonDiff;
                lighting += (moonAmbient + moonDirect) * isOutdoor;

                // Permanent manor lighting across all 18 physical lamps & lanterns (zero distance popping)
                lighting += calcPointLight(uLightPosRad[0], uLightColor[0], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[1], uLightColor[1], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[2], uLightColor[2], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[3], uLightColor[3], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[4], uLightColor[4], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[5], uLightColor[5], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[6], uLightColor[6], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[7], uLightColor[7], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[8], uLightColor[8], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[9], uLightColor[9], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[10], uLightColor[10], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[11], uLightColor[11], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[12], uLightColor[12], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[13], uLightColor[13], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[14], uLightColor[14], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[15], uLightColor[15], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[16], uLightColor[16], n, vWorldPos, viewDir);
                lighting += calcPointLight(uLightPosRad[17], uLightColor[17], n, vWorldPos, viewDir);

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
                vec3 fogColor = mix(vec3(0.045, 0.058, 0.095), vec3(0.016, 0.022, 0.038), uDarkMode);
                float fogFactor = clamp(exp(-camDist * fogDensity), 0.0, 1.0);
                vec3 finalColor = mix(fogColor, litColor, fogFactor);

                gl_FragColor = vec4(finalColor, clamp(texSample4.a * vAlpha, 0.0, 1.0));
            }
        """
    }
}

package com.example.engine3d

import android.opengl.GLES30
import android.opengl.Matrix

class PbrShaderProgram {
    private var programId: Int = 0
    private var uMvp = -1
    private var uModel = -1
    private var uCameraPos = -1
    private var uAlbedo = -1
    private var uMetallic = -1
    private var uRoughness = -1
    private var uClearcoat = -1
    private var uAlpha = -1
    private var uEmissive = -1
    private var uUseTexture = -1
    private var uTexture = -1
    private var uGlassMode = -1
    private var uPattern = -1

    private val mvpMatrix = FloatArray(16)

    fun compileIfNeeded() {
        if (programId != 0) return
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vs)
        GLES30.glAttachShader(programId, fs)
        GLES30.glLinkProgram(programId)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)

        uMvp = GLES30.glGetUniformLocation(programId, "uMvp")
        uModel = GLES30.glGetUniformLocation(programId, "uModel")
        uCameraPos = GLES30.glGetUniformLocation(programId, "uCameraPos")
        uAlbedo = GLES30.glGetUniformLocation(programId, "uAlbedo")
        uMetallic = GLES30.glGetUniformLocation(programId, "uMetallic")
        uRoughness = GLES30.glGetUniformLocation(programId, "uRoughness")
        uClearcoat = GLES30.glGetUniformLocation(programId, "uClearcoat")
        uAlpha = GLES30.glGetUniformLocation(programId, "uAlpha")
        uEmissive = GLES30.glGetUniformLocation(programId, "uEmissive")
        uUseTexture = GLES30.glGetUniformLocation(programId, "uUseTexture")
        uTexture = GLES30.glGetUniformLocation(programId, "uTexture")
        uGlassMode = GLES30.glGetUniformLocation(programId, "uGlassMode")
        uPattern = GLES30.glGetUniformLocation(programId, "uPattern")
    }

    fun use(cameraPos: FloatArray) {
        compileIfNeeded()
        GLES30.glUseProgram(programId)
        GLES30.glUniform3f(uCameraPos, cameraPos[0], cameraPos[1], cameraPos[2])
    }

    fun drawMesh(
        mesh: GpuMesh,
        modelMatrix: FloatArray,
        viewProjMatrix: FloatArray,
        r: Float,
        g: Float,
        b: Float,
        metallic: Float = 0.08f,
        roughness: Float = 0.35f,
        clearcoat: Float = 0.25f,
        alpha: Float = 1.0f,
        emissiveR: Float = 0f,
        emissiveG: Float = 0f,
        emissiveB: Float = 0f,
        textureId: Int = 0,
        glassMode: Boolean = false,
        patternType: Int = 0,
        unlitSprite: Boolean = false
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uAlbedo, r, g, b)
        GLES30.glUniform1f(uMetallic, metallic)
        GLES30.glUniform1f(uRoughness, roughness.coerceIn(0.06f, 0.98f))
        GLES30.glUniform1f(uClearcoat, clearcoat)
        GLES30.glUniform1f(uAlpha, alpha)
        GLES30.glUniform3f(uEmissive, emissiveR, emissiveG, emissiveB)
        GLES30.glUniform1i(uGlassMode, when {
            unlitSprite -> 2
            glassMode -> 1
            else -> 0
        })
        GLES30.glUniform1i(uPattern, patternType)

        if (textureId != 0) {
            GLES30.glUniform1i(uUseTexture, 1)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLES30.glUniform1i(uTexture, 0)
        } else {
            GLES30.glUniform1i(uUseTexture, 0)
        }

        mesh.draw()
    }

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
            precision highp float;
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;

            uniform mat4 uMvp;
            uniform mat4 uModel;

            out vec3 vWorldPos;
            out vec3 vNormal;
            out vec2 vUv;

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec3 vWorldPos;
            in vec3 vNormal;
            in vec2 vUv;

            uniform vec3 uCameraPos;
            uniform vec3 uAlbedo;
            uniform float uMetallic;
            uniform float uRoughness;
            uniform float uClearcoat;
            uniform float uAlpha;
            uniform vec3 uEmissive;
            uniform int uUseTexture;
            uniform sampler2D uTexture;
            uniform int uGlassMode;
            uniform int uPattern;

            out vec4 fragColor;

            const float PI = 3.14159265;

            float distributionGGX(vec3 N, vec3 H, float roughness) {
                float a = roughness * roughness;
                float a2 = a * a;
                float NdotH = max(dot(N, H), 0.0);
                float NdotH2 = NdotH * NdotH;
                float denom = (NdotH2 * (a2 - 1.0) + 1.0);
                return a2 / max(PI * denom * denom, 0.0001);
            }

            float geometrySchlick(float NdotV, float roughness) {
                float r = roughness + 1.0;
                float k = (r * r) / 8.0;
                return NdotV / max(NdotV * (1.0 - k) + k, 0.0001);
            }

            float geometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
                return geometrySchlick(max(dot(N, V), 0.0), roughness) *
                       geometrySchlick(max(dot(N, L), 0.0), roughness);
            }

            vec3 fresnelSchlick(float cosTheta, vec3 F0) {
                return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
            }

            vec3 evalLight(vec3 L, vec3 lightCol, vec3 N, vec3 V, vec3 baseCol, vec3 F0, float roughness, float metallic) {
                vec3 H = normalize(V + L);
                float NDF = distributionGGX(N, H, roughness);
                float G = geometrySmith(N, V, L, roughness);
                vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);

                vec3 num = NDF * G * F;
                float denom = 4.0 * max(dot(N, V), 0.0) * max(dot(N, L), 0.0) + 0.001;
                vec3 specular = num / denom;

                vec3 kS = F;
                vec3 kD = (vec3(1.0) - kS) * (1.0 - metallic);
                float NdotL = max(dot(N, L), 0.0);
                return (kD * baseCol / PI + specular) * lightCol * NdotL;
            }

            void main() {
                vec3 N = normalize(vNormal);
                vec3 V = normalize(uCameraPos - vWorldPos);

                vec4 texel = (uUseTexture == 1) ? texture(uTexture, vUv) : vec4(1.0);
                vec3 baseCol = uAlbedo * texel.rgb;
                float alphaOut = uAlpha * texel.a;

                if (uPattern == 1) {
                    // Procedural wood / marble subtle grain
                    float grain = sin(vWorldPos.x * 16.0 + sin(vWorldPos.z * 7.0) * 1.4) * 0.04;
                    baseCol = clamp(baseCol + vec3(grain), 0.0, 1.0);
                }

                // Unlit soft shadow / additive sprites when alpha texture is used with uGlassMode == 2
                if (uGlassMode == 2) {
                    fragColor = vec4(baseCol + uEmissive, alphaOut);
                    return;
                }

                vec3 F0 = mix(vec3(0.04), baseCol, uMetallic);

                // Key warm overhead spotlight + cool sky fill + warm rim light
                vec3 L1 = normalize(vec3(3.2, 8.5, 4.0) - vWorldPos);
                vec3 L2 = normalize(vec3(-4.5, 5.0, -3.5) - vWorldPos);
                vec3 L3 = normalize(vec3(0.0, 3.0, -6.5) - vWorldPos);

                vec3 Lo = vec3(0.0);
                Lo += evalLight(L1, vec3(2.45, 2.38, 2.25), N, V, baseCol, F0, uRoughness, uMetallic);
                Lo += evalLight(L2, vec3(0.75, 0.92, 1.28), N, V, baseCol, F0, uRoughness, uMetallic);
                Lo += evalLight(L3, vec3(1.10, 0.95, 0.72), N, V, baseCol, F0, uRoughness, uMetallic);

                // Clearcoat specular highlight
                if (uClearcoat > 0.01) {
                    vec3 H1 = normalize(V + L1);
                    float coatNdf = distributionGGX(N, H1, 0.12);
                    float fres = pow(1.0 - max(dot(N, V), 0.0), 4.0);
                    Lo += vec3(0.32) * coatNdf * uClearcoat * 0.16 + vec3(0.35, 0.45, 0.65) * fres * uClearcoat * 0.45;
                }

                // Hemisphere ambient
                float hemi = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 ambient = mix(vec3(0.10, 0.12, 0.18), vec3(0.28, 0.31, 0.40), hemi) * baseCol;

                vec3 color = ambient + Lo + uEmissive;

                if (uGlassMode == 1) {
                    float rim = pow(1.0 - max(dot(N, V), 0.0), 2.3);
                    alphaOut = clamp(uAlpha + rim * 0.62, 0.14, 0.90);
                    color += vec3(0.55, 0.78, 1.0) * rim * 0.65;
                }

                // ACES Filmic-like tone mapping + gamma
                color = color / (color + vec3(1.0));
                color = pow(color, vec3(1.0 / 2.2));
                fragColor = vec4(color, alphaOut);
            }
        """
    }
}

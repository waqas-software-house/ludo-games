package com.example.engine3d

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GpuMesh(
    vertices: FloatArray,
    indices: IntArray
) {
    private var vaoId: Int = 0
    private var vboId: Int = 0
    private var iboId: Int = 0
    val indexCount: Int = indices.size

    private val vertexData: FloatArray = vertices
    private val indexData: IntArray = indices

    fun ensureUploaded() {
        if (vaoId != 0) return

        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vaoId = vaos[0]
        vboId = bufs[0]
        iboId = bufs[1]

        val vBuf: FloatBuffer = ByteBuffer.allocateDirect(vertexData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(vertexData)
                position(0)
            }

        val iBuf: IntBuffer = ByteBuffer.allocateDirect(indexData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asIntBuffer()
            .apply {
                put(indexData)
                position(0)
            }

        GLES30.glBindVertexArray(vaoId)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexData.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexData.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = 8 * 4 // pos(3) + normal(3) + uv(2)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)

        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        ensureUploaded()
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vaoId != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
            GLES30.glDeleteBuffers(2, intArrayOf(vboId, iboId), 0)
            vaoId = 0
            vboId = 0
            iboId = 0
        }
    }
}

object MeshFactory {

    private class MeshBuilder {
        val verts = ArrayList<Float>(512)
        val inds = ArrayList<Int>(512)

        fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Int {
            val idx = verts.size / 8
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(u); verts.add(v)
            return idx
        }

        fun addTri(a: Int, b: Int, c: Int) {
            inds.add(a); inds.add(b); inds.add(c)
        }

        fun addQuad(a: Int, b: Int, c: Int, d: Int) {
            inds.add(a); inds.add(b); inds.add(c)
            inds.add(a); inds.add(c); inds.add(d)
        }

        fun build(): GpuMesh = GpuMesh(verts.toFloatArray(), inds.toIntArray())
    }

    /** Horizontal plane centered at origin facing +Y. */
    fun createPlane(width: Float, depth: Float): GpuMesh {
        val hw = width * 0.5f
        val hd = depth * 0.5f
        val b = MeshBuilder()
        val v0 = b.addVertex(-hw, 0f, -hd, 0f, 1f, 0f, 0f, 0f)
        val v1 = b.addVertex(hw, 0f, -hd, 0f, 1f, 0f, 1f, 0f)
        val v2 = b.addVertex(hw, 0f, hd, 0f, 1f, 0f, 1f, 1f)
        val v3 = b.addVertex(-hw, 0f, hd, 0f, 1f, 0f, 0f, 1f)
        b.addQuad(v0, v3, v2, v1)
        return b.build()
    }

    /** Unit or sized box centered at origin with crisp per-face normals & [0..1] UVs. */
    fun createBox(width: Float, height: Float, depth: Float): GpuMesh {
        val x = width * 0.5f
        val y = height * 0.5f
        val z = depth * 0.5f
        val b = MeshBuilder()

        fun face(
            p0: Triple<Float, Float, Float>,
            p1: Triple<Float, Float, Float>,
            p2: Triple<Float, Float, Float>,
            p3: Triple<Float, Float, Float>,
            n: Triple<Float, Float, Float>
        ) {
            val i0 = b.addVertex(p0.first, p0.second, p0.third, n.first, n.second, n.third, 0f, 1f)
            val i1 = b.addVertex(p1.first, p1.second, p1.third, n.first, n.second, n.third, 1f, 1f)
            val i2 = b.addVertex(p2.first, p2.second, p2.third, n.first, n.second, n.third, 1f, 0f)
            val i3 = b.addVertex(p3.first, p3.second, p3.third, n.first, n.second, n.third, 0f, 0f)
            b.addQuad(i0, i1, i2, i3)
        }

        // Top (+Y): UV (0,0) = (-x,-z) -> (1,1) = (+x,+z)
        run {
            val i0 = b.addVertex(-x, y, -z, 0f, 1f, 0f, 0f, 0f)
            val i1 = b.addVertex(x, y, -z, 0f, 1f, 0f, 1f, 0f)
            val i2 = b.addVertex(x, y, z, 0f, 1f, 0f, 1f, 1f)
            val i3 = b.addVertex(-x, y, z, 0f, 1f, 0f, 0f, 1f)
            b.addQuad(i0, i3, i2, i1)
        }
        // Bottom (-Y)
        face(Triple(-x, -y, -z), Triple(x, -y, -z), Triple(x, -y, z), Triple(-x, -y, z), Triple(0f, -1f, 0f))
        // Front (+Z)
        face(Triple(-x, -y, z), Triple(x, -y, z), Triple(x, y, z), Triple(-x, y, z), Triple(0f, 0f, 1f))
        // Back (-Z)
        face(Triple(x, -y, -z), Triple(-x, -y, -z), Triple(-x, y, -z), Triple(x, y, -z), Triple(0f, 0f, -1f))
        // Right (+X)
        face(Triple(x, -y, z), Triple(x, -y, -z), Triple(x, y, -z), Triple(x, y, z), Triple(1f, 0f, 0f))
        // Left (-X)
        face(Triple(-x, -y, -z), Triple(-x, -y, z), Triple(-x, y, z), Triple(-x, y, -z), Triple(-1f, 0f, 0f))

        return b.build()
    }

    /** Beveled / chamfered block (great for 2048 tiles & 3D dice). */
    fun createChamferedBlock(width: Float, height: Float, depth: Float, bevel: Float = 0.08f): GpuMesh {
        val hx = width * 0.5f
        val hy = height * 0.5f
        val hz = depth * 0.5f
        val bv = bevel.coerceAtMost(minOf(hx, hy, hz) * 0.45f)
        val ix = hx - bv
        val iy = hy - bv
        val iz = hz - bv

        val b = MeshBuilder()

        fun quad(
            p0: Triple<Float, Float, Float>,
            p1: Triple<Float, Float, Float>,
            p2: Triple<Float, Float, Float>,
            p3: Triple<Float, Float, Float>,
            nx: Float, ny: Float, nz: Float,
            uvTop: Boolean = false
        ) {
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            val ux = nx / len; val uy = ny / len; val uz = nz / len
            val i0 = b.addVertex(p0.first, p0.second, p0.third, ux, uy, uz, 0f, if (uvTop) 0f else 1f)
            val i1 = b.addVertex(p1.first, p1.second, p1.third, ux, uy, uz, 1f, if (uvTop) 0f else 1f)
            val i2 = b.addVertex(p2.first, p2.second, p2.third, ux, uy, uz, 1f, if (uvTop) 1f else 0f)
            val i3 = b.addVertex(p3.first, p3.second, p3.third, ux, uy, uz, 0f, if (uvTop) 1f else 0f)
            b.addQuad(i0, i1, i2, i3)
        }

        // Top inset face (+Y)
        quad(Triple(-ix, hy, -iz), Triple(-ix, hy, iz), Triple(ix, hy, iz), Triple(ix, hy, -iz), 0f, 1f, 0f, uvTop = true)
        // Bottom face (-Y)
        quad(Triple(-ix, -hy, -iz), Triple(ix, -hy, -iz), Triple(ix, -hy, iz), Triple(-ix, -hy, iz), 0f, -1f, 0f)

        // 4 main side faces
        quad(Triple(-ix, -iy, hz), Triple(ix, -iy, hz), Triple(ix, iy, hz), Triple(-ix, iy, hz), 0f, 0f, 1f)
        quad(Triple(ix, -iy, -hz), Triple(-ix, -iy, -hz), Triple(-ix, iy, -hz), Triple(ix, iy, -hz), 0f, 0f, -1f)
        quad(Triple(hx, -iy, iz), Triple(hx, -iy, -iz), Triple(hx, iy, -iz), Triple(hx, iy, iz), 1f, 0f, 0f)
        quad(Triple(-hx, -iy, -iz), Triple(-hx, -iy, iz), Triple(-hx, iy, iz), Triple(-hx, iy, -iz), -1f, 0f, 0f)

        // 4 top bevels
        quad(Triple(-ix, iy, hz), Triple(ix, iy, hz), Triple(ix, hy, iz), Triple(-ix, hy, iz), 0f, 1f, 1f)
        quad(Triple(ix, iy, -hz), Triple(-ix, iy, -hz), Triple(-ix, hy, -iz), Triple(ix, hy, -iz), 0f, 1f, -1f)
        quad(Triple(hx, iy, iz), Triple(hx, iy, -iz), Triple(ix, hy, -iz), Triple(ix, hy, iz), 1f, 1f, 0f)
        quad(Triple(-hx, iy, -iz), Triple(-hx, iy, iz), Triple(-ix, hy, iz), Triple(-ix, hy, -iz), -1f, 1f, 0f)

        // 4 bottom bevels
        quad(Triple(-ix, -hy, iz), Triple(ix, -hy, iz), Triple(ix, -iy, hz), Triple(-ix, -iy, hz), 0f, -1f, 1f)
        quad(Triple(ix, -hy, -iz), Triple(-ix, -hy, -iz), Triple(-ix, -iy, -hz), Triple(ix, -iy, -hz), 0f, -1f, -1f)
        quad(Triple(ix, -hy, iz), Triple(ix, -hy, -iz), Triple(hx, -iy, -iz), Triple(hx, -iy, iz), 1f, -1f, 0f)
        quad(Triple(-ix, -hy, -iz), Triple(-ix, -hy, iz), Triple(-hx, -iy, iz), Triple(-hx, -iy, -iz), -1f, -1f, 0f)

        // 4 vertical corner bevels
        quad(Triple(ix, -iy, hz), Triple(hx, -iy, iz), Triple(hx, iy, iz), Triple(ix, iy, hz), 1f, 0f, 1f)
        quad(Triple(hx, -iy, -iz), Triple(ix, -iy, -hz), Triple(ix, iy, -hz), Triple(hx, iy, -iz), 1f, 0f, -1f)
        quad(Triple(-ix, -iy, -hz), Triple(-hx, -iy, -iz), Triple(-hx, iy, -iz), Triple(-ix, iy, -hz), -1f, 0f, -1f)
        quad(Triple(-hx, -iy, iz), Triple(-ix, -iy, hz), Triple(-ix, iy, hz), Triple(-hx, iy, iz), -1f, 0f, 1f)

        return b.build()
    }

    /** Cylinder centered vertically in Y [-height/2 .. +height/2]. */
    fun createCylinder(radiusTop: Float, radiusBottom: Float, height: Float, segments: Int = 28): GpuMesh {
        val b = MeshBuilder()
        val hy = height * 0.5f
        val slopeY = (radiusBottom - radiusTop) / height.coerceAtLeast(0.001f)

        for (i in 0..segments) {
            val u = i.toFloat() / segments
            val theta = u * 2.0 * PI
            val cx = cos(theta).toFloat()
            val cz = sin(theta).toFloat()
            val nLen = sqrt(1f + slopeY * slopeY)
            val nx = cx / nLen
            val ny = slopeY / nLen
            val nz = cz / nLen

            b.addVertex(cx * radiusTop, hy, cz * radiusTop, nx, ny, nz, u, 0f)
            b.addVertex(cx * radiusBottom, -hy, cz * radiusBottom, nx, ny, nz, u, 1f)
        }
        for (i in 0 until segments) {
            val top0 = i * 2
            val bot0 = i * 2 + 1
            val top1 = (i + 1) * 2
            val bot1 = (i + 1) * 2 + 1
            b.addQuad(top0, bot0, bot1, top1)
        }

        // Top cap
        val topCenter = b.addVertex(0f, hy, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
        val topStart = b.verts.size / 8
        for (i in 0..segments) {
            val theta = (i.toDouble() / segments) * 2.0 * PI
            val cx = cos(theta).toFloat()
            val cz = sin(theta).toFloat()
            b.addVertex(cx * radiusTop, hy, cz * radiusTop, 0f, 1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f)
        }
        for (i in 0 until segments) {
            b.addTri(topCenter, topStart + i + 1, topStart + i)
        }

        // Bottom cap
        val botCenter = b.addVertex(0f, -hy, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
        val botStart = b.verts.size / 8
        for (i in 0..segments) {
            val theta = (i.toDouble() / segments) * 2.0 * PI
            val cx = cos(theta).toFloat()
            val cz = sin(theta).toFloat()
            b.addVertex(cx * radiusBottom, -hy, cz * radiusBottom, 0f, -1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f)
        }
        for (i in 0 until segments) {
            b.addTri(botCenter, botStart + i, botStart + i + 1)
        }

        return b.build()
    }

    /** UV Sphere centered at origin. */
    fun createSphere(radius: Float, rings: Int = 20, sectors: Int = 28): GpuMesh {
        val b = MeshBuilder()
        for (r in 0..rings) {
            val v = r.toFloat() / rings
            val phi = v * PI
            val sinPhi = sin(phi).toFloat()
            val cosPhi = cos(phi).toFloat()
            for (s in 0..sectors) {
                val u = s.toFloat() / sectors
                val theta = u * 2.0 * PI
                val nx = sinPhi * cos(theta).toFloat()
                val ny = cosPhi
                val nz = sinPhi * sin(theta).toFloat()
                b.addVertex(nx * radius, ny * radius, nz * radius, nx, ny, nz, u, v)
            }
        }
        val stride = sectors + 1
        for (r in 0 until rings) {
            for (s in 0 until sectors) {
                val a = r * stride + s
                val d = (r + 1) * stride + s
                val c = (r + 1) * stride + (s + 1)
                val e = r * stride + (s + 1)
                b.addQuad(a, d, c, e)
            }
        }
        return b.build()
    }

    /** Lathe-turned 3D Ludo pawn (base at Y=0, crown at Y=1.0). */
    fun createLudoPawn(segments: Int = 24): GpuMesh {
        // Profile (radius, y)
        val profile = listOf(
            0.00f to 0.00f,
            0.46f to 0.00f,
            0.48f to 0.09f,
            0.42f to 0.16f,
            0.34f to 0.22f,
            0.22f to 0.42f,
            0.16f to 0.62f,
            0.26f to 0.67f,
            0.19f to 0.72f,
            0.27f to 0.80f,
            0.30f to 0.89f,
            0.24f to 0.98f,
            0.12f to 1.03f,
            0.00f to 1.05f
        )
        return createLatheMesh(profile, segments)
    }

    /** Double-walled hollow open-top glass vial for Ball Sort (bottom at Y=0). */
    fun createGlassTube(outerRadius: Float, innerRadius: Float, height: Float, segments: Int = 28): GpuMesh {
        val profile = listOf(
            0.0f to 0.0f,
            outerRadius * 0.92f to 0.0f,
            outerRadius to 0.08f,
            outerRadius to height - 0.06f,
            (outerRadius + innerRadius) * 0.5f to height,
            innerRadius to height - 0.04f,
            innerRadius to 0.10f,
            0.0f to 0.08f
        )
        return createLatheMesh(profile, segments)
    }

    private fun createLatheMesh(profile: List<Pair<Float, Float>>, segments: Int): GpuMesh {
        val b = MeshBuilder()
        val ringCount = profile.size
        for (i in 0 until ringCount) {
            val (r, y) = profile[i]
            val prev = profile[(i - 1).coerceAtLeast(0)]
            val next = profile[(i + 1).coerceAtMost(ringCount - 1)]
            val dr = next.first - prev.first
            val dy = next.second - prev.second
            // Outward normal perpendicular to tangent (dr, dy)
            val nr = dy
            val ny = -dr
            val len = sqrt(nr * nr + ny * ny).coerceAtLeast(1e-5f)
            val unr = nr / len
            val uny = ny / len

            val v = i.toFloat() / (ringCount - 1).coerceAtLeast(1)
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val theta = u * 2.0 * PI
                val cx = cos(theta).toFloat()
                val cz = sin(theta).toFloat()
                b.addVertex(cx * r, y, cz * r, cx * unr, uny, cz * unr, u, v)
            }
        }
        val stride = segments + 1
        for (i in 0 until ringCount - 1) {
            for (s in 0 until segments) {
                val a = i * stride + s
                val d = (i + 1) * stride + s
                val c = (i + 1) * stride + (s + 1)
                val e = i * stride + (s + 1)
                b.addQuad(a, d, c, e)
            }
        }
        return b.build()
    }

    /** Precision 3D torus ring for pocket bezels, vial collars, and pedestals. */
    fun createTorusRing(
        majorRadius: Float,
        minorRadius: Float,
        majorSegments: Int = 28,
        minorSegments: Int = 12
    ): GpuMesh {
        val b = MeshBuilder()
        for (i in 0..majorSegments) {
            val u = i.toFloat() / majorSegments
            val theta = u * 2.0 * PI
            val cosT = cos(theta).toFloat()
            val sinT = sin(theta).toFloat()
            for (j in 0..minorSegments) {
                val v = j.toFloat() / minorSegments
                val phi = v * 2.0 * PI
                val cosP = cos(phi).toFloat()
                val sinP = sin(phi).toFloat()
                val r = majorRadius + minorRadius * cosP
                val x = r * cosT
                val y = minorRadius * sinP
                val z = r * sinT
                val nx = cosP * cosT
                val ny = sinP
                val nz = cosP * sinT
                b.addVertex(x, y, z, nx, ny, nz, u, v)
            }
        }
        val stride = minorSegments + 1
        for (i in 0 until majorSegments) {
            for (j in 0 until minorSegments) {
                val a = i * stride + j
                val c = (i + 1) * stride + j
                val d = (i + 1) * stride + (j + 1)
                val e = i * stride + (j + 1)
                b.addQuad(a, e, d, c)
            }
        }
        return b.build()
    }

    /**
     * Beveled 3D die mapping faces to a 3x2 atlas:
     * (0,0)=1 (+Y), (1,0)=2 (+Z), (2,0)=3 (+X), (0,1)=4 (-X), (1,1)=5 (-Z), (2,1)=6 (-Y).
     */
    fun createDiceCube(size: Float = 0.54f, bevel: Float = 0.065f): GpuMesh {
        val h = size * 0.5f
        val bv = bevel.coerceAtMost(h * 0.38f)
        val ih = h - bv
        val b = MeshBuilder()

        fun addAtlasQuad(
            p0: Triple<Float, Float, Float>,
            p1: Triple<Float, Float, Float>,
            p2: Triple<Float, Float, Float>,
            p3: Triple<Float, Float, Float>,
            nx: Float, ny: Float, nz: Float,
            cellCol: Int, cellRow: Int,
            solidIvory: Boolean = false
        ) {
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            val ux = nx / len; val uy = ny / len; val uz = nz / len
            val u0: Float; val v0: Float; val u1: Float; val v1: Float
            if (solidIvory) {
                u0 = 0.02f; v0 = 0.02f; u1 = 0.04f; v1 = 0.04f
            } else {
                val padU = 0.015f
                val padV = 0.02f
                u0 = cellCol / 3f + padU
                u1 = (cellCol + 1) / 3f - padU
                v0 = cellRow / 2f + padV
                v1 = (cellRow + 1) / 2f - padV
            }
            val i0 = b.addVertex(p0.first, p0.second, p0.third, ux, uy, uz, u0, v0)
            val i1 = b.addVertex(p1.first, p1.second, p1.third, ux, uy, uz, u1, v0)
            val i2 = b.addVertex(p2.first, p2.second, p2.third, ux, uy, uz, u1, v1)
            val i3 = b.addVertex(p3.first, p3.second, p3.third, ux, uy, uz, u0, v1)
            b.addQuad(i0, i1, i2, i3)
        }

        // Top (+Y) -> 1 pip (0,0)
        addAtlasQuad(Triple(-ih, h, -ih), Triple(-ih, h, ih), Triple(ih, h, ih), Triple(ih, h, -ih), 0f, 1f, 0f, 0, 0)
        // Bottom (-Y) -> 6 pips (2,1)
        addAtlasQuad(Triple(-ih, -h, ih), Triple(-ih, -h, -ih), Triple(ih, -h, -ih), Triple(ih, -h, ih), 0f, -1f, 0f, 2, 1)
        // Front (+Z) -> 2 pips (1,0)
        addAtlasQuad(Triple(-ih, ih, h), Triple(-ih, -ih, h), Triple(ih, -ih, h), Triple(ih, ih, h), 0f, 0f, 1f, 1, 0)
        // Back (-Z) -> 5 pips (1,1)
        addAtlasQuad(Triple(ih, ih, -h), Triple(ih, -ih, -h), Triple(-ih, -ih, -h), Triple(-ih, ih, -h), 0f, 0f, -1f, 1, 1)
        // Right (+X) -> 3 pips (2,0)
        addAtlasQuad(Triple(h, ih, ih), Triple(h, -ih, ih), Triple(h, -ih, -ih), Triple(h, ih, -ih), 1f, 0f, 0f, 2, 0)
        // Left (-X) -> 4 pips (0,1)
        addAtlasQuad(Triple(-h, ih, -ih), Triple(-h, -ih, -ih), Triple(-h, -ih, ih), Triple(-h, ih, ih), -1f, 0f, 0f, 0, 1)

        // Chamfer bevels sampled from pure ivory margin
        fun bevelQuad(
            p0: Triple<Float, Float, Float>,
            p1: Triple<Float, Float, Float>,
            p2: Triple<Float, Float, Float>,
            p3: Triple<Float, Float, Float>,
            nx: Float, ny: Float, nz: Float
        ) = addAtlasQuad(p0, p1, p2, p3, nx, ny, nz, 0, 0, solidIvory = true)

        // 4 top bevels
        bevelQuad(Triple(-ih, ih, h), Triple(ih, ih, h), Triple(ih, h, ih), Triple(-ih, h, ih), 0f, 1f, 1f)
        bevelQuad(Triple(ih, ih, -h), Triple(-ih, ih, -h), Triple(-ih, h, -ih), Triple(ih, h, -ih), 0f, 1f, -1f)
        bevelQuad(Triple(h, ih, ih), Triple(h, ih, -ih), Triple(ih, h, -ih), Triple(ih, h, ih), 1f, 1f, 0f)
        bevelQuad(Triple(-h, ih, -ih), Triple(-h, ih, ih), Triple(-ih, h, ih), Triple(-ih, h, -ih), -1f, 1f, 0f)
        // 4 bottom bevels
        bevelQuad(Triple(-ih, -h, ih), Triple(ih, -h, ih), Triple(ih, -ih, h), Triple(-ih, -ih, h), 0f, -1f, 1f)
        bevelQuad(Triple(ih, -h, -ih), Triple(-ih, -h, -ih), Triple(-ih, -ih, -h), Triple(ih, -ih, -h), 0f, -1f, -1f)
        bevelQuad(Triple(ih, -h, ih), Triple(ih, -h, -ih), Triple(h, -ih, -ih), Triple(h, -ih, ih), 1f, -1f, 0f)
        bevelQuad(Triple(-ih, -h, -ih), Triple(-ih, -h, ih), Triple(-h, -ih, ih), Triple(-h, -ih, -ih), -1f, -1f, 0f)
        // 4 vertical corner bevels
        bevelQuad(Triple(ih, -ih, h), Triple(h, -ih, ih), Triple(h, ih, ih), Triple(ih, ih, h), 1f, 0f, 1f)
        bevelQuad(Triple(h, -ih, -ih), Triple(ih, -ih, -h), Triple(ih, ih, -h), Triple(h, ih, -ih), 1f, 0f, -1f)
        bevelQuad(Triple(-ih, -ih, -h), Triple(-h, -ih, -ih), Triple(-h, ih, -ih), Triple(-ih, ih, -h), -1f, 0f, -1f)
        bevelQuad(Triple(-h, -ih, ih), Triple(-ih, -ih, h), Triple(-ih, ih, h), Triple(-h, ih, ih), -1f, 0f, 1f)

        return b.build()
    }
}

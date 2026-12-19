package com.pocketfl.daw.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.pocketfl.daw.model.DawProject
import java.io.File

data class SavedProjectSummary(
    val id: String,
    val name: String,
    val lastModifiedMs: Long
)

class ProjectRepository(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private fun projectDir(projectId: String): File =
        File(projectsRoot, projectId).apply { mkdirs() }

    private fun samplesDir(projectId: String): File =
        File(projectDir(projectId), "samples").apply { mkdirs() }

    fun saveProject(project: DawProject): Boolean {
        return try {
            val file = File(projectDir(project.id), "project.pfl")
            file.writeText(ProjectSerializer.toJsonString(project))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadProject(projectId: String): DawProject? {
        return try {
            val file = File(projectDir(projectId), "project.pfl")
            if (!file.exists()) return null
            ProjectSerializer.fromJsonString(file.readText())
        } catch (_: Exception) {
            null
        }
    }

    fun listSavedProjects(): List<SavedProjectSummary> {
        val dirs = projectsRoot.listFiles() ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val file = File(dir, "project.pfl")
            if (!file.exists()) return@mapNotNull null
            try {
                val p = ProjectSerializer.fromJsonString(file.readText())
                SavedProjectSummary(p.id, p.name, file.lastModified())
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.lastModifiedMs }
    }

    fun importFileIntoProject(projectId: String, uri: Uri, fallbackExt: String): Pair<String, ByteArray>? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val displayName = queryDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.$fallbackExt"
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dest = File(samplesDir(projectId), safeName)
            dest.writeBytes(bytes)
            safeName to bytes
        } catch (_: Exception) {
            null
        }
    }

    fun readProjectAssetBytes(projectId: String, relativeFileName: String): ByteArray? {
        val file = File(samplesDir(projectId), relativeFileName)
        return if (file.exists()) file.readBytes() else null
    }

    fun saveRecordedWavBytes(projectId: String, fileName: String, wavBytes: ByteArray): String? {
        return try {
            val dest = File(samplesDir(projectId), fileName)
            dest.writeBytes(wavBytes)
            fileName
        } catch (_: Exception) {
            null
        }
    }

    fun readUriBytes(uri: Uri): Pair<String, ByteArray>? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val name = queryDisplayName(uri) ?: "imported"
            name to bytes
        } catch (_: Exception) {
            null
        }
    }

    fun getTempExportFile(fileName: String): File =
        File(context.cacheDir, fileName)

    fun publishWavToMusicFolder(sourceFile: File, displayName: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/PocketFL")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Music/PocketFL/$displayName"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "PocketFL").apply { mkdirs() }
                val out = File(dir, displayName)
                sourceFile.copyTo(out, overwrite = true)
                out.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }
}

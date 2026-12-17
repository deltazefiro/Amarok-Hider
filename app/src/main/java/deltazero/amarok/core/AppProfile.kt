package deltazero.amarok.core

import java.util.UUID
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * A named set of managed app keys (`AppKey` strings) that can be switched as a whole: switching
 * replaces the managed app list with [apps] and, while hidden, hides/reveals the difference.
 */
data class AppProfile(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val apps: Set<String>,
) {
  fun toJson(): JSONObject =
    JSONObject().put("id", id).put("name", name).put("apps", JSONArray(apps.toList()))

  companion object {
    const val DEFAULT_NAME = "Default"

    fun fromJson(obj: JSONObject): AppProfile? {
      val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
      val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
      val array = obj.optJSONArray("apps") ?: JSONArray()
      val apps = buildSet {
        for (i in 0 until array.length()) {
          val value = array.optString(i)
          if (value.isNotBlank()) add(AppKey.canonicalize(value))
        }
      }
      return AppProfile(id, name, apps)
    }

    fun encode(profiles: List<AppProfile>): String =
      JSONArray().apply { profiles.forEach { put(it.toJson()) } }.toString()

    fun decode(encoded: String?): List<AppProfile> {
      if (encoded.isNullOrBlank()) return emptyList()
      val array =
        try {
          JSONArray(encoded)
        } catch (_: JSONException) {
          return emptyList()
        }
      return buildList {
        for (i in 0 until array.length()) {
          array.optJSONObject(i)?.let(::fromJson)?.let(::add)
        }
      }
    }
  }
}

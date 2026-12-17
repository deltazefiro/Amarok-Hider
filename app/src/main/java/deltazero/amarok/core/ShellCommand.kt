package deltazero.amarok.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class CommandTrigger {
  APP_HIDDEN,
  APP_REVEALED,
  FOLDER_HIDDEN,
  FOLDER_REVEALED,
  HIDE_FINISHED,
  REVEAL_FINISHED,
  HIDDEN,
  PARTIAL,
  VISIBLE,
  PROFILE_SWITCHED,
}

data class ShellCommand(
  val id: String,
  val trigger: CommandTrigger,
  val command: String,
  val allowExternal: Boolean = false,
)

internal fun List<ShellCommand>.encodeCommands(): String {
  val array = JSONArray()
  for (entry in this) {
    array.put(
      JSONObject()
        .put("id", entry.id)
        .put("trigger", entry.trigger.name)
        .put("command", entry.command)
        .put("allowExternal", entry.allowExternal)
    )
  }
  return array.toString()
}

internal fun decodeCommands(encoded: String?): List<ShellCommand> {
  if (encoded == null) return emptyList()
  val array =
    try {
      JSONArray(encoded)
    } catch (_: JSONException) {
      return emptyList()
    }
  return buildList {
    for (index in 0 until array.length()) {
      val entry = array.optJSONObject(index) ?: continue
      val id = entry.opt("id") as? String ?: continue
      val command = entry.opt("command") as? String ?: continue
      if (id.isBlank() || command.isBlank()) continue
      val trigger = CommandTrigger.entries.find { it.name == entry.opt("trigger") } ?: continue
      add(ShellCommand(id, trigger, command, entry.opt("allowExternal") == true))
    }
  }
}

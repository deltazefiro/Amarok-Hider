package deltazero.amarok.core

/**
 * Stable identity of a managed app: `"<userId>:<packageName>"`, e.g. `"0:com.tencent.mm"` for the
 * primary user or `"999:com.tencent.mm"` for a clone profile (MIUI/Xiaomi dual apps, work profile
 * clones). Legacy entries stored without a prefix belong to user 0.
 */
data class AppKey(val userId: Int, val packageName: String) {
  override fun toString(): String = "$userId:$packageName"

  companion object {
    const val PRIMARY_USER_ID = 0

    @JvmStatic
    fun parse(raw: String): AppKey {
      val separator = raw.indexOf(':')
      if (separator > 0) {
        val userId = raw.substring(0, separator).toIntOrNull()
        val packageName = raw.substring(separator + 1)
        if (userId != null && packageName.isNotEmpty()) return AppKey(userId, packageName)
      }
      return AppKey(PRIMARY_USER_ID, raw)
    }

    @JvmStatic fun of(userId: Int, packageName: String): String = "$userId:$packageName"

    /** Upgrades legacy bare package names to the `"0:<pkg>"` form. */
    @JvmStatic fun canonicalize(raw: String): String = parse(raw).toString()

    @JvmStatic fun packageNameOf(raw: String): String = parse(raw).packageName

    @JvmStatic fun userIdOf(raw: String): Int = parse(raw).userId
  }
}

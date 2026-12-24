p = "app/src/main/java/com/nexora/companion/NexoraSyncManager.kt"
s = open(p, "r", encoding="utf-8").read()

s = s.replace("import org.json.JSONObject", "import org.json.JSONArray\nimport org.json.JSONObject", 1)

old_keys = '    private const val KEY_LAST_TS = "last_ts"'
new_keys = '''    private const val KEY_LAST_TS = "last_ts"
    private const val KEY_MISTAKES = "cached_mistakes"
    private const val KEY_SOLVED_IDS = "solved_mistake_ids"

    data class MistakeItem(val id: Int, val topic: String, val question: String)

    fun getTwoMistakes(ctx: Context): List<MistakeItem> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MISTAKES, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val out = mutableListOf<MistakeItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            out.add(MistakeItem(obj.getInt("id"), obj.optString("topic", "Review"), obj.getString("question")))
            if (out.size == 2) break
        }
        return out
    }

    fun markMistakesSolved(ctx: Context, ids: List<Int>) {
        if (ids.isEmpty()) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cached = JSONArray(prefs.getString(KEY_MISTAKES, "[]") ?: "[]")
        val kept = JSONArray()
        for (i in 0 until cached.length()) {
            val obj = cached.getJSONObject(i)
            if (obj.getInt("id") !in ids) kept.put(obj)
        }
        val solved = JSONArray(prefs.getString(KEY_SOLVED_IDS, "[]") ?: "[]")
        ids.forEach { solved.put(it) }
        prefs.edit().putString(KEY_MISTAKES, kept.toString()).putString(KEY_SOLVED_IDS, solved.toString()).apply()
        syncNow(ctx, null, null)
    }'''
assert old_keys in s
s = s.replace(old_keys, new_keys, 1)

old_pay = '                        if (!tamperAlert.isNullOrBlank()) put("tamper_alert", tamperAlert)\n                    }'
new_pay = '''                        if (!tamperAlert.isNullOrBlank()) put("tamper_alert", tamperAlert)
                        val sr = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SOLVED_IDS, "[]") ?: "[]"
                        val sa = JSONArray(sr)
                        if (sa.length() > 0) put("solved_mistake_ids", sa)
                    }'''
assert old_pay in s
s = s.replace(old_pay, new_pay, 1)

old_bm = '                    val bonusMin = json.optInt("bonus_minutes", 0)'
new_bm = '''                    val bonusMin = json.optInt("bonus_minutes", 0)
                    val ma = json.optJSONArray("mistakes")
                    val ed = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    if (ma != null) ed.putString(KEY_MISTAKES, ma.toString())
                    ed.putString(KEY_SOLVED_IDS, "[]").apply()'''
assert old_bm in s
s = s.replace(old_bm, new_bm, 1)

open(p, "w", encoding="utf-8").write(s)
print("PATCH_2A_OK")

package com.doubaohsk.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class DoubaoAccessibilityService : AccessibilityService() {

    private val seenExact = LinkedHashSet<String>()
    private var lastEmitted = ""
    private var lastEmitTime = 0L

    private val ignoredExact = setOf(
        "豆包",
        "对话",
        "领新年礼盒",
        "AI 创作",
        "AI创作",
        "录音转写",
        "拍题答疑",
        "AI 同传",
        "AI同传",
        "买前问豆包",
        "AI 写歌",
        "AI写歌",
        "作业批改",
        "更多技能",
        "按住说话",
        "选择情景",
        "正在听",
        "正在听...",
        "正在听…",
        "已获取精确时间",
        "今天",
        "昨天",
        "前天"
    )

    private val ignoredSubstrings = listOf(
        "选择情景",
        "正在听",
        "内容由 AI 生成",
        "AI 生成可能有误",
        "注意核实",
        "已获取精确时间",
        "已搜索",
        "正在思考"
    )

    private val timestampRegex = Regex(
        "^(?:(?:今天|昨天|前天)\\s*)?(?:\\d{1,2}月\\d{1,2}日(?:\\s*\\d{1,2}:\\d{2})?|\\d{1,2}:\\d{2})$"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg == applicationContext.packageName) return

        val targetPkg = AppPrefs.getTargetPackage(this)
        if (targetPkg.isNotBlank() && pkg != targetPkg) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                extractAndEmit(event)
            }
        }
    }

    private fun extractAndEmit(event: AccessibilityEvent) {
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels.coerceAtLeast(1)
        val screenH = dm.heightPixels.coerceAtLeast(1)
        val minY = (screenH * 0.10f).toInt()
        val maxY = (screenH * 0.82f).toInt()

        val collected = mutableListOf<Pair<String, Boolean>>()
        val source = rootInActiveWindow ?: event.source
        if (source != null) {
            collectChineseNodes(source, collected, depth = 0, screenW = screenW, minY = minY, maxY = maxY)
        } else {
            event.text?.forEach { cs ->
                val t = cs?.toString()?.trim().orEmpty()
                if (isCandidate(t)) collected.add(t to false)
            }
        }

        val now = System.currentTimeMillis()
        for ((raw, isUser) in collected) {
            val cleaned = cleanText(raw)
            if (!isCandidate(cleaned)) continue

            if (seenExact.contains(cleaned)) continue

            if (lastEmitted.isNotEmpty() && cleaned.startsWith(lastEmitted) && (now - lastEmitTime) < 900L) {
                continue
            }

            remember(cleaned)
            lastEmitted = cleaned
            lastEmitTime = now
            TranscriptBus.emitChineseText(cleaned, isUser)
        }
    }

    private fun collectChineseNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<Pair<String, Boolean>>,
        depth: Int,
        screenW: Int,
        minY: Int,
        maxY: Int
    ) {
        if (depth > 22) return
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty() && isCandidate(text)) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val validBounds = rect.width() > 0 && rect.height() > 0
            val inConversationBand = !validBounds || (rect.centerY() in minY..maxY)
            if (inConversationBand) {
                // On Doubao chat screen, user bubbles are right-aligned blue pills.
                val isUser = validBounds &&
                    rect.left > (screenW * 0.30f).toInt() &&
                    rect.right > (screenW * 0.72f).toInt()
                out.add(text to isUser)
            }
        }
        val childCount = node.childCount
        for (i in 0 until childCount) {
            val child = node.getChild(i) ?: continue
            collectChineseNodes(child, out, depth + 1, screenW, minY, maxY)
        }
    }

    private fun cleanText(s: String): String =
        s.replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()

    private fun isCandidate(text: String): Boolean {
        val t = text.trim()
        if (t.length < 2 || t.length > 300) return false
        if (ignoredExact.contains(t)) return false
        if (timestampRegex.matches(t)) return false
        if (ignoredSubstrings.any { t.contains(it) && t.length <= 28 }) return false
        return PinyinHelperUtil.containsEnoughChinese(t, minChars = 2)
    }

    private fun remember(text: String) {
        seenExact.add(text)
        if (seenExact.size > 100) {
            val it = seenExact.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    override fun onInterrupt() {
        // No-op
    }
}

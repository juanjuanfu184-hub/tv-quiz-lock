package com.tvquizlock.mvp.data

import android.content.Context
import org.json.JSONArray
import java.io.IOException
import kotlin.random.Random

class QuizRepository(private val context: Context) {

    fun load(city: String, grade: Int, subject: String): List<Question> {
        val assetCity = when (city) {
            "北京", "beijing" -> "beijing"
            "广东", "广州", "guangzhou" -> "guangzhou"
            else -> null
        }
        if (assetCity != null && grade in 1..6) {
            val path = "question-bank/$assetCity/grade$grade/$subject.json"
            try {
                val text = context.assets.open(path).bufferedReader().use { it.readText() }
                val parsed = parse(text, city, grade, subject)
                if (parsed.isNotEmpty()) return parsed
            } catch (e: IOException) { }
        }
        return generate(city, grade, subject)
    }

    fun loadRandom(city: String, grade: Int, subject: String, count: Int): List<Question> =
        load(city, grade, subject).shuffled().take(count)

    fun loadSimilar(q: Question): List<Question> =
        load(q.city, q.grade, q.subject).filter { it.knowledgePoint == q.knowledgePoint && it.id != q.id }

    private fun parse(text: String, city: String, grade: Int, subject: String): List<Question> {
        val out = mutableListOf<Question>()
        val arr = JSONArray(text)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val options = mutableListOf<String>()
            val opts = o.getJSONArray("options")
            for (j in 0 until opts.length()) options += opts.getString(j)
            if (options.size != 4) continue
            out += Question(
                id = o.optString("id"), city = city,
                grade = o.optInt("grade", grade),
                subject = o.optString("subject", subject),
                knowledgePoint = o.optString("knowledgePoint"),
                stem = o.optString("stem"), options = options,
                answerIndex = o.optInt("answerIndex", 0).coerceIn(0, 3),
                explanation = o.optString("explanation"),
                difficulty = o.optInt("difficulty", 1).coerceIn(1, 3)
            )
        }
        return out
    }

    private fun generate(city: String, grade: Int, subject: String): List<Question> =
        when (subject) {
            "math" -> mathQuestions(city, grade)
            "english" -> poolQuestions(city, grade, subject, ENGLISH)
            else -> poolQuestions(city, grade, subject, CHINESE)
        }

    private fun q(city: String, grade: Int, subject: String, kp: String,
                  stem: String, correct: String, wrong: List<String>,
                  expl: String, rnd: Random): Question {
        val options = (wrong.take(3) + correct).shuffled(rnd)
        return Question(
            id = "gen-$subject-$grade-${stem.hashCode()}",
            city = city, grade = grade, subject = subject, knowledgePoint = kp,
            stem = stem, options = options, answerIndex = options.indexOf(correct),
            explanation = expl, difficulty = 1
        )
    }

    private fun mathQuestions(city: String, grade: Int): List<Question> {
        val rnd = Random(city.hashCode() * 31 + grade)
        val out = mutableListOf<Question>()
        val max = when (grade) { 1 -> 20; 2 -> 100; 3 -> 1000; 4 -> 10000; else -> 100000 }
        repeat(14) {
            val a = rnd.nextInt(2, max / 2); val b = rnd.nextInt(2, max / 2)
            val plus = rnd.nextBoolean()
            val ans = if (plus) a + b else a - b
            val stem = if (plus) "$a + $b = ?" else "$a - $b = ?"
            out += q(city, grade, "math", "四则运算", stem, ans.toString(),
                listOf((ans + 1).toString(), (ans - 1).toString(), (ans + 10).toString()),
                "仔细算一算：$stem $ans", rnd)
        }
        if (grade >= 2) repeat(10) {
            val a = rnd.nextInt(2, if (grade <= 3) 10 else 99)
            val b = rnd.nextInt(2, 10)
            val ans = a * b
            out += q(city, grade, "math", "乘法", "$a × $b = ?", ans.toString(),
                listOf((ans + a).toString(), (ans - b).toString(), (ans + 1).toString()),
                "$a × $b = $ans", rnd)
        }
        if (grade >= 5) repeat(6) {
            val a = rnd.nextInt(2, 20); val b = rnd.nextInt(2, 20)
            val ans = a * a + b
            out += q(city, grade, "math", "乘方", "$a² + $b = ?", ans.toString(),
                listOf((a * 2 + b).toString(), (ans + a).toString(), (ans - 1).toString()),
                "$a² = ${a * a}，再加 $b 得 $ans", rnd)
        }
        return out
    }

    private data class PoolItem(val stem: String, val correct: String,
                                val wrong: List<String>, val expl: String)

    private fun poolQuestions(city: String, grade: Int, subject: String,
                              pools: Map<Int, List<PoolItem>>): List<Question> {
        val band = when (grade) { 1, 2 -> 1; 3, 4 -> 3; 5, 6 -> 5; else -> 7 }
        val rnd = Random(city.hashCode() * 17 + grade)
        return pools[band].orEmpty().map {
            q(city, grade, subject, if (subject == "english") "词汇" else "语文基础",
                it.stem, it.correct, it.wrong, it.expl, rnd)
        }
    }

    companion object {
        private val CHINESE = mapOf(
            1 to listOf(
                PoolItem("“日”的意思是？", "太阳", listOf("月亮", "星星", "云朵"), "日就是太阳。"),
                PoolItem("下面哪个是声母？", "b", listOf("a", "o", "e"), "b 是声母。"),
                PoolItem("“一、二、三”后面是？", "四", listOf("五", "六", "十"), "一、二、三、四。"),
                PoolItem("“大”的反义词是？", "小", listOf("多", "高", "长"), "大对小。"),
                PoolItem("“水”一共有几画？", "4画", listOf("3画", "5画", "6画"), "水字4画。"),
                PoolItem("下面哪个词是动物？", "小猫", listOf("桌子", "书包", "苹果"), "小猫是动物。")
            ),
            3 to listOf(
                PoolItem("“春眠不觉晓”的下一句是？", "处处闻啼鸟", listOf("夜来风雨声", "花落知多少", "举头望明月"), "孟浩然《春晓》。"),
                PoolItem("“仔细”的近义词是？", "认真", listOf("马虎", "粗心", "随便"), "仔细就是认真。"),
                PoolItem("下面哪个字是形声字？", "河", listOf("日", "月", "山"), "河是形声字。"),
                PoolItem("“他跑得飞快”用了什么修辞？", "夸张", listOf("比喻", "拟人", "排比"), "飞快是夸张。"),
                PoolItem("一年有几个季节？", "4个", listOf("2个", "3个", "12个"), "春夏秋冬。"),
                PoolItem("“掩耳盗铃”告诉我们？", "自欺欺人没有用", listOf("偷东西要小心", "耳朵很重要", "铃铛很响"), "自欺欺人。")
            ),
            5 to listOf(
                PoolItem("《静夜思》的作者是？", "李白", listOf("杜甫", "白居易", "苏轼"), "李白。"),
                PoolItem("“迫不及待”的意思是？", "急得不能再等", listOf("慢慢等待", "不想去", "已经到达"), "非常急切。"),
                PoolItem("下面哪句是比喻句？", "月亮像小船", listOf("他跑得快", "花开了", "我爱读书"), "月亮比作小船。"),
                PoolItem("“三顾茅庐”讲的是谁请谁？", "刘备请诸葛亮", listOf("曹操请关羽", "孙权请周瑜", "唐僧请孙悟空"), "刘备请诸葛亮。"),
                PoolItem("修饰动词用哪个？", "地", listOf("的", "得", "都一样"), "状语后用“地”。"),
                PoolItem("中国四大名著不包括？", "《聊斋志异》", listOf("《西游记》", "《红楼梦》", "《水浒传》"), "四大名著不含聊斋。")
            ),
            7 to listOf(
                PoolItem("“学而时习之”的下一句？", "不亦说乎", listOf("不亦乐乎", "有朋自远方来", "人不知而不愠"), "不亦说乎。"),
                PoolItem("“锲而不舍”的意思是？", "坚持不懈", listOf("半途而废", "雕刻石头", "舍不得"), "有恒心。"),
                PoolItem("鲁迅的原名是？", "周树人", listOf("周作人", "郭沫若", "茅盾"), "周树人。"),
                PoolItem("下面哪个是文言虚词？", "之", listOf("山", "水", "人"), "之是虚词。"),
                PoolItem("《岳阳楼记》作者是？", "范仲淹", listOf("欧阳修", "苏轼", "王安石"), "范仲淹。"),
                PoolItem("“先天下之忧而忧”出自？", "《岳阳楼记》", listOf("《醉翁亭记》", "《陋室铭》", "《爱莲说》"), "岳阳楼记。")
            )
        )
        private val ENGLISH = mapOf(
            1 to listOf(
                PoolItem("“苹果”用英语怎么说？", "apple", listOf("banana", "cat", "dog"), "apple。"),
                PoolItem("“猫”用英语怎么说？", "cat", listOf("dog", "pig", "bird"), "cat。"),
                PoolItem("数字“3”用英语怎么说？", "three", listOf("two", "four", "five"), "three。"),
                PoolItem("“红色”用英语怎么说？", "red", listOf("blue", "green", "black"), "red。"),
                PoolItem("打招呼说？", "Hello", listOf("Goodbye", "Sorry", "Thanks"), "Hello。"),
                PoolItem("“书”用英语怎么说？", "book", listOf("pen", "bag", "desk"), "book。")
            ),
            3 to listOf(
                PoolItem("“学校”用英语怎么说？", "school", listOf("home", "park", "shop"), "school。"),
                PoolItem("He ___ a student.", "is", listOf("are", "am", "be"), "He 后用 is。"),
                PoolItem("“昨天”用英语怎么说？", "yesterday", listOf("today", "tomorrow", "now"), "yesterday。"),
                PoolItem("big 的反义词是？", "small", listOf("long", "tall", "fast"), "small。"),
                PoolItem("“我喜欢英语”怎么说？", "I like English.", listOf("I am English.", "I go English.", "Me like English."), "I like English."),
                PoolItem("“星期一”是？", "Monday", listOf("Sunday", "Friday", "Saturday"), "Monday。")
            ),
            5 to listOf(
                PoolItem("She ___ to school every day.", "goes", listOf("go", "going", "gone"), "goes。"),
                PoolItem("good 的比较级是？", "better", listOf("gooder", "more good", "best"), "better。"),
                PoolItem("Yesterday I ___ football.", "played", listOf("play", "plays", "playing"), "played。"),
                PoolItem("“图书馆”是？", "library", listOf("hospital", "museum", "station"), "library。"),
                PoolItem("There ___ two books on the desk.", "are", listOf("is", "am", "be"), "are。"),
                PoolItem("“因为”用英语怎么说？", "because", listOf("but", "so", "or"), "because。")
            ),
            7 to listOf(
                PoolItem("If it ___ tomorrow, we will stay home.", "rains", listOf("rain", "will rain", "rained"), "rains。"),
                PoolItem("The book ___ by Lu Xun.", "was written", listOf("wrote", "write", "writing"), "was written。"),
                PoolItem("“尽管”用英语怎么说？", "although", listOf("because", "unless", "until"), "although。"),
                PoolItem("He has lived here ___ 2020.", "since", listOf("for", "from", "at"), "since。"),
                PoolItem("“决定做某事”是？", "decide to do", listOf("decide doing", "decide do", "decide did"), "decide to do。"),
                PoolItem("Which is correct?", "Neither of them is right.", listOf("Neither of them are right.", "Neither of them be right.", "Neither of them right."), "is。")
            )
        )
    }
}

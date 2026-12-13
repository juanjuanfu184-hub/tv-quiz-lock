# 电视答题锁 · 题库（MVP v0.1）

> **声明：示例题为 MVP 验证用，未经教研终审，正式商用前需教研审核。**
> 本题库不声称已通过教研审核；未大段引用已出版教材原文，古诗只引用常见名句（单句/两句），其余为原创编写的题目与解析。

## 规模与校验结果（已校验，2026-12-09）

| 项目 | 结果 |
|---|---|
| 城市 × 年级 × 科目 | 北京、广州 × 1–6 年级 × 语文、数学、英语 = **36 个组合** |
| 题库文件 | **36 个**（`beijing/grade1-6/{chinese,math,english}.json`、`guangzhou/grade1-6/{chinese,math,english}.json`），另有 `catalog.json`、`schema.json`、本 README 与生成脚本 `generate.py` |
| 总题数 | **720 道**（每组合 20 道） |
| 校验方法 | `python -m json.tool` 逐文件校验全部 36 个题库文件 + `catalog.json`（共 37 个文件），**全部合法 JSON**；另用 Python 脚本逐题核查 |
| 校验通过项 | 每文件恰好 20 题；每题恰好 4 个选项且 4 项互不重复；`answerIndex` 全部在 0–3 内；每文件难度分布恰好 **12 道难度 1、6 道难度 2、2 道难度 3**；`id` 全部唯一；同一文件内题干无重复；`city/grade/subject` 与文件路径一致；数学算式题（加减乘除）逐题验算答案正确，无错误 |
| 京粤差异 | 同年级同科目，北京与广州题干不同比例：语文 **30%–45%**、英语 **35%–55%**、数学 **75%–90%**（数学因算式数字按城市种子随机生成而差异更大）。均达到“30% 以上不同”的要求。广州英语含粤人版常见词汇与本地内容（如 morning tea、dim sum、Canton Tower、Pearl River）；北京语文含北京版常见篇目倾向与本地内容（如天安门、故宫、长城、胡同、四合院） |

## 字段含义

每道题是一个 JSON 对象，字段见 `schema.json`：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | string | 唯一题号，格式 `{city}-g{grade}-{subject}-{序号}`，如 `beijing-g1-chinese-01` |
| `city` | string | `beijing`（北京）/ `guangzhou`（广州） |
| `grade` | int | 1–6（小学年级） |
| `subject` | string | `chinese`（语文）/ `math`（数学）/ `english`（英语） |
| `knowledgePoint` | string | 知识点名称，与 `catalog.json` 目录一致，如“20以内加减法” |
| `stem` | string | 题干。低年级字少、描述简短；不用图片，用文字描述代替图片 |
| `options` | string[4] | 恰好 4 个选项，互不重复 |
| `answerIndex` | int 0–3 | 正确答案在 `options` 中的下标 |
| `explanation` | string | 答案解析，一句话，答错/答对后可简短展示 |
| `difficulty` | int 1–3 | 1 容易 / 2 中等 / 3 较难；每组合 20 题固定为 12/6/2 |

示例（`beijing/grade1/chinese.json` 第 1 题）：

```json
{
  "id": "beijing-g1-chinese-01",
  "city": "beijing",
  "grade": 1,
  "subject": "chinese",
  "knowledgePoint": "汉字组词",
  "stem": "“花”可以组成哪个词？",
  "options": ["花朵", "花火", "花山", "花人"],
  "answerIndex": 0,
  "explanation": "“花朵”是常用词。",
  "difficulty": 1
}
```

## 目录

`catalog.json` 按 `城市 > 年级 > 科目` 列出知识点目录，每科每年级 3–5 个知识点，并注明每科 20 题的难度分布（难度 1：12 道、难度 2：6 道、难度 3：2 道）。示例：一年级数学——20以内加减法、认识图形、认识钟表、比较大小。

## 遥控器适配规则

- 全部题目都是**选择题、恰好 4 个选项**，不设填空、连线、口头作答题。
- 方向键（上/下/左/右）在 4 个选项间移动焦点；**确认键（OK）提交答案**；返回键退出答题（按产品规则处理，不计分）。
- 选项排布建议 2×2 网格（电视大屏可读），焦点项高亮、字号不小于 28px（按 UI 规范）；低年级题目字少，题干一行能读完为宜。
- 答对：继续播放；答错：显示 `explanation` 一句话解析后，继续出下一题（直到答对才解锁，具体轮次由产品逻辑定）。
- 建议按 `difficulty` 由易到难出题：先出难度 1，再出难度 2、3；同一年级内不跨年级出题。
- 题目加载：按 `city + grade + subject` 读对应文件（如北京一年级语文读 `beijing/grade1/chinese.json`），每次随机打乱出题顺序，但不改变 `answerIndex` 与选项的对应关系。

## 内容来源与生成方式

- 数学：Python 脚本按年级算式变化生成（加减乘除、进位、应用题数字变化、图形、钟表、分数、百分数、圆等），算式题已逐题验算。
- 语文：拼音、组词、近义词/反义词、多音字、成语、修辞、古诗名句、阅读常识等模板 + 真实内容库；古诗只引常见名句，不大段引用教材原文。
- 英语：单词、句型、日常用语等真实内容；广州版含粤人版常见词汇与本地内容，北京版含本地内容。
- 生成脚本：`generate.py`（`python3 generate.py` 可重新生成全部 36 个文件 + `catalog.json`；固定随机种子，结果可复现）。改题后请重新跑校验（见下）。

## 如何扩展

1. 在 `generate.py` 的 `CH_COMMON / CH_BJ / CH_GZ / EN_COMMON / EN_BJ / EN_GZ` 内容库中按年级追加条目（格式：`(知识点, 题干, (选项1, 选项2, 选项3, 选项4), 答案下标, 解析, 难度)`），或在 `gen_math` 中追加年级算式模板；城市专属题放在 `*_BJ / *_GZ` 中（每组合至少保留 6 道城市专属题，以保持 30% 以上差异）。
2. 在 `CATALOG` 中同步追加知识点名称。
3. 运行 `python3 generate.py` 重新生成，再跑校验：`for f in beijing/grade*/[a-z]*.json guangzhou/grade*/[a-z]*.json catalog.json; do python3 -m json.tool "$f" > /dev/null || echo "INVALID $f"; done`，并核查每文件 20 题、每题 4 选项、`answerIndex` 在 0–3 内、难度分布 12/6/2。
4. 新增城市/年级/科目时，按同样目录结构新增文件夹与文件，并在 `catalog.json` 与本 README 的规模表中同步更新。

## 文件组织

```
question-bank/
├── README.md            # 本文件
├── schema.json          # 题库 JSON Schema
├── catalog.json         # 城市 > 年级 > 科目 知识点目录 + 难度分布
├── generate.py          # 生成脚本（可复现）
├── beijing/
│   ├── grade1/{chinese,math,english}.json
│   ├── grade2/{chinese,math,english}.json
│   ├── grade3/{chinese,math,english}.json
│   ├── grade4/{chinese,math,english}.json
│   ├── grade5/{chinese,math,english}.json
│   └── grade6/{chinese,math,english}.json
└── guangzhou/           # 同上
    └── grade1-6/{chinese,math,english}.json
```

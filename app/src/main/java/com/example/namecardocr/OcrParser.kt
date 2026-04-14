package com.example.namecardocr

// ML Kit の OCR 結果 Text を使うための import です
import com.google.mlkit.vision.text.Text

// OCRで1行ごとに使う情報をまとめるデータクラスです
data class OcrLine(
    // 行の文字列そのものです
    val text: String,

    // 行の見た目の高さの近似値です
    val height: Int,

    // 行の上端位置です。小さいほど上にあります
    val top: Int,

    // 行の左端位置です。小さいほど左にあります
    val left: Int,

    // 行の右端位置です
    val right: Int,

    // 行の下端位置です
    val bottom: Int
)

// OCR補正後の結果をまとめるデータクラスです
data class OcrParseResult(
    // OCR全文です
    val rawText: String,

    // 名前候補です
    val nameCandidate: String?,

    // 会社名候補です
    val companyCandidate: String?,

    // 役職候補です
    val titleCandidate: String?,

    // メール候補です
    val emailCandidate: String?,

    // 電話番号候補一覧です（TEL / 携帯 など）
    val phoneCandidates: List<String>,

    // FAX番号候補です
    val faxCandidate: String?,

    // URL候補です
    val urlCandidate: String?,

    // 住所候補です
    val addressCandidate: String?,

    // OCR行一覧です
    val lines: List<OcrLine>
)

// OCR補正ロジックをまとめた object です
object OcrParser {

    // 会社名の強い手がかりです
    private val strongCompanyKeywords = listOf(
        "株式会社",
        "有限会社",
        "合同会社",
        "合資会社",
        "合名会社",
        "Inc",
        "INC",
        "Ltd",
        "LTD",
        "Co., Ltd",
        "Co.,Ltd",
        "Company",
        "COMPANY",
        "Corporation",
        "CORPORATION"
    )

    // 会社名の補助的な手がかりです
    private val weakCompanyKeywords = listOf(
        "建築",
        "設計",
        "建設",
        "工務店",
        "不動産",
        "事務所",
        "Architects",
        "ARCHITECTS",
        "Architecture",
        "ARCHITECTURE",
        "Design",
        "DESIGN",
        "Studio",
        "STUDIO",
        "Office",
        "OFFICE",
        "研究所",
        "商事",
        "産業",
        "印刷",
        "製作所",
        "製作",
        "製造",
        "企画",
        "開発",
        "営業所",
        "支店",
        "本社",
        "センター",
        "センタ一"
    )

    private val companyKeywords = strongCompanyKeywords + weakCompanyKeywords

    // 役職の強い手がかりです
    private val strongTitleKeywords = listOf(
        "代表",
        "代表取締役",
        "取締役",
        "社長",
        "会長",
        "副社長",
        "専務",
        "常務",
        "執行役員",
        "役員",
        "部長",
        "副部長",
        "課長",
        "係長",
        "主任",
        "所長",
        "室長",
        "店長",
        "支店長",
        "本部長",
        "統括",
        "責任者",
        "現場監督",
        "研究員",
        "技師",
        "総務",
        "人事",
        "経理",
        "財務",
        "秘書",
        "顧問",
        "相談役",
        "マネージャー",
        "シニアマネージャー",
        "ゼネラルマネージャー",
        "セールス",
        "セールス担当",
        "アシスタント",
        "スタッフ",
        "コンサルタント",
        "プロデューサー",
        "ディレクター",
        "アーキテクト",
        "パートナー",
        "Manager",
        "MANAGER",
        "Senior Manager",
        "General Manager",
        "Sales",
        "SALES",
        "Sales Manager",
        "Director",
        "DIRECTOR",
        "Managing Director",
        "Executive Director",
        "CEO",
        "COO",
        "CFO",
        "CTO",
        "CMO",
        "President",
        "PRESIDENT",
        "Vice President",
        "VP",
        "Principal",
        "PRINCIPAL",
        "Partner",
        "PARTNER"
    )

    // 役職の補助的な手がかりです
    private val weakTitleKeywords = listOf(
        "担当",
        "営業",
        "営業部",
        "営業課",
        "営業担当",
        "企画",
        "企画部",
        "企画担当",
        "設計",
        "設計部",
        "設計室",
        "デザイン",
        "デザイナー",
        "施工",
        "監督",
        "工事部",
        "開発",
        "開発部",
        "開発担当",
        "研究",
        "技術",
        "技術部",
        "技術担当",
        "技術営業",
        "広報",
        "広報部",
        "Consultant",
        "CONSULTANT",
        "Engineer",
        "ENGINEER",
        "Architect",
        "ARCHITECT",
        "Designer",
        "DESIGNER",
        "Producer",
        "PRODUCER",
        "Assistant",
        "ASSISTANT",
        "Staff",
        "STAFF"
    )

    private val titleKeywords = strongTitleKeywords + weakTitleKeywords

    // 住所の強い手がかりです
    private val strongAddressKeywords = listOf(
        "〒",
        "丁目",
        "番地",
        "番",
        "号",
        "ビル",
        "マンション",
        "ハイツ",
        "荘",
        "階"
    )

    // 住所の補助的な地名接尾辞です
    private val weakAddressKeywords = listOf(
        "都",
        "道",
        "府",
        "県",
        "市",
        "区",
        "町",
        "村"
    )

    private val addressKeywords = strongAddressKeywords + weakAddressKeywords

    // メールによく使われるドメイン後置詞です
    private val commonEmailDomainSuffixes = listOf(
        ".com", ".co.jp", ".jp", ".net", ".org", ".io",
        ".co", ".biz", ".info", ".me", ".tv", ".ac.jp",
        ".ne.jp", ".or.jp", ".go.jp", ".ed.jp"
    )

    // メールの前置きラベルとして名刺によく現れる表記です
    // 「必ず書いてある」わけではないので補助的に使います
    private val emailLabelKeywords = listOf(
        "email", "e-mail", "e mail", "mail", "Email", "E-mail", "E-Mail",
        "EMAIL", "E-MAIL", "MAIL", "Mail",
        "メール", "電子メール", "eメール", "Ｅメール",
        "アドレス", "メールアドレス"
    )

    // OCR結果全体を解析して候補を返す関数です
    fun parseVisionText(visionText: Text): OcrParseResult {
        // 1行ごとの情報をためるリストです
        val lines = mutableListOf<OcrLine>()

        // TextBlockごとに回します（linesを先に全部収集します）
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val lineText = line.text.trim()
                if (lineText.isBlank()) continue

                val box = line.boundingBox
                val height = box?.height() ?: 0
                val top = box?.top ?: 99999
                val left = box?.left ?: 99999
                val right = box?.right ?: 99999
                val bottom = box?.bottom ?: (top + height)

                lines.add(
                    OcrLine(
                        text = lineText,
                        height = height,
                        top = top,
                        left = left,
                        right = right,
                        bottom = bottom
                    )
                )
            }
        }

        val orderedLines = sortLinesInReadingOrder(lines)

        // OCR全文です
        val rawText = orderedLines.joinToString("\n") { it.text }

        // 固く取れるものを先に抽出します
        // ※ emailはlines情報も使って多段階で探します
        val emailCandidate = findEmail(rawText, orderedLines)
        val (phoneCandidates, faxCandidate) = findPhoneNumbersWithLabels(rawText, orderedLines)
        val urlCandidate = findUrl(rawText)

        // 役職候補です
        val titleCandidate = findTitleCandidate(orderedLines)

        // 会社名候補です
        val companyCandidate = findCompanyCandidate(orderedLines)

        // 住所候補です（linesが揃った後に呼びます）
        val addressCandidate = findAddressCandidate(orderedLines)

        // 名前候補です
        val nameCandidate = findNameCandidate(
            lines = orderedLines,
            emailCandidate = emailCandidate,
            phoneCandidates = phoneCandidates,
            urlCandidate = urlCandidate,
            companyCandidate = companyCandidate,
            titleCandidate = titleCandidate
        )

        return OcrParseResult(
            rawText = rawText,
            nameCandidate = nameCandidate,
            companyCandidate = companyCandidate,
            titleCandidate = titleCandidate,
            emailCandidate = emailCandidate,
            phoneCandidates = phoneCandidates,
            faxCandidate = faxCandidate,
            urlCandidate = urlCandidate,
            lines = orderedLines,
            addressCandidate = addressCandidate
        )
    }

    // OCR 行を上から下、同一行内では左から右の自然な読み順へ並べます
    private fun sortLinesInReadingOrder(lines: List<OcrLine>): List<OcrLine> {
        if (lines.size <= 1) return lines

        val sortedByTop = lines.sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left })
        val medianHeight = sortedByTop.map { it.height }.filter { it > 0 }.sorted()
            .let { heights ->
                if (heights.isEmpty()) 24 else heights[heights.size / 2]
            }
        val rowThreshold = maxOf(12, medianHeight / 2)

        val rows = mutableListOf<MutableList<OcrLine>>()
        for (line in sortedByTop) {
            val lastRow = rows.lastOrNull()
            if (lastRow == null) {
                rows.add(mutableListOf(line))
                continue
            }

            val rowCenter = lastRow.map { (it.top + it.bottom) / 2 }.average()
            val lineCenter = (line.top + line.bottom) / 2.0
            if (kotlin.math.abs(lineCenter - rowCenter) <= rowThreshold) {
                lastRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        return rows.flatMap { row ->
            row.sortedWith(compareBy<OcrLine> { it.left }.thenBy { it.top })
        }
    }

    // ====================================================================
    // メールアドレス抽出（多段階戦略）
    // ====================================================================

    // メールアドレスを多段階で抽出する関数です
    // 戦略の優先順位:
    //   0. ラベル先行探索（email: / E-mail / メール: などの直後を最優先）
    //   1. 全文正規化 → 標準正規表現
    //   2. 各行スペース除去 → 標準正規表現
    //   3. 隣接2行連結 → 標準正規表現
    //   4. 全文スペース除去 → 標準正規表現
    //   5. @/＠含む行 → 寛容な正規表現
    private fun findEmail(rawText: String, lines: List<OcrLine>): String? {

        // --- 戦略0: ラベル先行探索（最優先）---
        // "Email:", "E-mail", "メール:" などが検出できた場合、
        // その行の区切り文字以降、または次の行を優先して検査します
        val labelGuided = findEmailByLabel(lines)
        if (labelGuided != null) return labelGuided

        // --- 戦略1: 全文を正規化してから標準正規表現で探す ---
        val normalizedFull = normalizeForEmail(rawText)
        val standard = extractEmailByRegex(normalizedFull)
        if (standard != null) return standard

        // --- 戦略2: 各行をスペース除去した上で探す ---
        // OCRがメールの途中にスペースを挿入するケースに対応します
        for (line in lines) {
            val noSpace = normalizeForEmail(line.text)
                .replace(" ", "").replace("　", "")
            val found = extractEmailByRegex(noSpace)
            if (found != null) return found
        }

        // --- 戦略3: 隣接2行を連結して探す ---
        // メールが改行で分断されているケースに対応します
        for (i in 0 until lines.size - 1) {
            val combined = normalizeForEmail(lines[i].text + lines[i + 1].text)
                .replace(" ", "").replace("　", "")
            val found = extractEmailByRegex(combined)
            if (found != null) return found
        }

        // --- 戦略4: 全文のスペース除去版で再試行 ---
        val noSpaceFull = normalizeForEmail(rawText)
            .replace(" ", "").replace("　", "")
        val fallback = extractEmailByRegex(noSpaceFull)
        if (fallback != null) return fallback

        // --- 戦略5: @/＠を含む行に対して寛容な正規表現で探す ---
        // スペースあり版を先に試み、ラベルとアドレスの混入を防ぎます
        for (line in lines) {
            val normalized = normalizeForEmail(line.text)
            if (!normalized.contains('@')) continue
            val withSpaces = extractEmailPermissive(normalized)
            if (withSpaces != null) return withSpaces
            val noSpace = normalized.replace(" ", "").replace("　", "")
            val permissive = extractEmailPermissive(noSpace)
            if (permissive != null) return permissive
        }

        return null
    }

    // ラベル（Email: / メール: 等）を手がかりにメールを探す関数です
    // ラベルがある行の区切り以降、または次の行を優先的に検査します
    // ラベルが存在しない名刺でも他の戦略が続くため必須ではありません
    private fun findEmailByLabel(lines: List<OcrLine>): String? {
        for (i in lines.indices) {
            val lineText = lines[i].text
            val normalizedLine = normalizeForEmail(lineText)

            // この行にメールラベルが含まれているか確認します
            val hasLabel = emailLabelKeywords.any { kw ->
                normalizedLine.contains(kw, ignoreCase = true)
            }
            if (!hasLabel) continue

            // ① スペースを保持したまま正規表現で探します（最優先）
            //    "E-mail kobe@example.jp" のようにスペースが自然な区切りになるケース
            //    → スペースを除去するとラベル文字がローカルパートに混入するため先に試みます
            val withSpaces = extractEmailByRegex(normalizedLine)
            if (withSpaces != null) return withSpaces

            // ② コロン区切り（: または ：）がある場合、その後ろだけ検査します
            val separatorIdx = normalizedLine.indexOfFirst { it == ':' || it == '：' }
            if (separatorIdx >= 0) {
                val afterSep = normalizedLine.substring(separatorIdx + 1).trim()
                val found = extractEmailByRegex(afterSep)
                    ?: extractEmailByRegex(afterSep.replace(" ", ""))
                    ?: extractEmailPermissive(afterSep.replace(" ", ""))
                if (found != null) return found
            }

            // ③ ラベルキーワードを行頭から取り除いた残りを検査します
            //    "E-mailkobe@example.jp"（スペースなし直結）のようなケースに対応します
            val stripped = stripEmailLabelPrefix(normalizedLine)
            if (stripped.isNotBlank() && stripped != normalizedLine) {
                val found = extractEmailByRegex(stripped.trim())
                    ?: extractEmailByRegex(stripped.replace(" ", ""))
                    ?: extractEmailPermissive(stripped.replace(" ", ""))
                if (found != null) return found
            }

            // ④ 行全体スペース除去（ラベルと値が完全に結合しているケースの最終手段）
            //    このケースではラベル混入リスクがあるため最後に試みます
            val wholeLineNoSpace = normalizedLine.replace(" ", "")
            val wholeLineFound = extractEmailPermissive(wholeLineNoSpace)
            if (wholeLineFound != null) return wholeLineFound

            // ⑤ 次の行を検査します（ラベルと値が別行になっているケース）
            if (i + 1 < lines.size) {
                val nextLine = normalizeForEmail(lines[i + 1].text)
                val nextFound = extractEmailByRegex(nextLine)
                    ?: extractEmailByRegex(nextLine.replace(" ", ""))
                    ?: extractEmailPermissive(nextLine.replace(" ", ""))
                if (nextFound != null) return nextFound
            }
        }
        return null
    }

    // ラベルキーワードを行頭から除去してメール値の部分だけを返すヘルパーです
    // "E-mail kobe@..." → "kobe@..."
    // "メール：kobe@..." → "kobe@..."
    private fun stripEmailLabelPrefix(normalizedLine: String): String {
        val lower = normalizedLine.lowercase()
        // 長いキーワードを優先して一致させます
        for (kw in emailLabelKeywords.sortedByDescending { it.length }) {
            val kwLower = kw.lowercase()
            if (lower.startsWith(kwLower)) {
                return normalizedLine.substring(kwLower.length)
                    .trimStart(':', '：', ' ', '　', '\t')
            }
        }
        return normalizedLine
    }

    // 標準のメール正規表現で抽出して後処理する関数です
    // 正規表現本体に [@＠] を含め、正規化前後どちらでも検出できるようにします
    private fun extractEmailByRegex(text: String): String? {
        val regex = Regex("[A-Za-z0-9._%+\\-]{1,64}[@＠][A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
        val match = regex.find(text)?.value ?: return null
        return postProcessEmail(match)
    }

    // 寛容なメール正規表現（OCRノイズが多い場合）で抽出する関数です
    // ローカル部・ドメイン部ともに少し緩めにマッチします
    private fun extractEmailPermissive(text: String): String? {
        val regex = Regex("[A-Za-z0-9._%+\\-]{1,64}[@＠][A-Za-z0-9\\-]{2,}\\.[A-Za-z]{2,6}")
        val match = regex.find(text)?.value ?: return null
        return postProcessEmail(match)
    }

    // OCR系ノイズを考慮した文字正規化関数です
    // 全角→半角変換および混入しやすい誤認識文字の補正を行います
    private fun normalizeForEmail(text: String): String {
        val sb = StringBuilder(text.length)
        for (char in text) {
            when {
                // 全角＠ → 半角@
                char == '＠' -> sb.append('@')
                // 全角ピリオド → 半角ドット
                char == '．' -> sb.append('.')
                // 全角ハイフン類 → 半角ハイフン
                char == '－' || char == '‐' || char == '–' || char == '—' -> sb.append('-')
                // 全角アンダースコア → 半角
                char == '＿' -> sb.append('_')
                // 全角プラス → 半角
                char == '＋' -> sb.append('+')
                // 中黒・中点 → ドット（"name·domain.jp" のようなケース）
                char == '·' || char == '・' || char == '•' || char == '･' -> sb.append('.')
                // 全角英数字・記号 → 半角（全角ASCII範囲: ！～）
                char in '！'..'～' -> sb.append((char.code - 0xFEE0).toChar())
                // その他はそのまま
                else -> sb.append(char)
            }
        }
        return sb.toString()
    }

    // メールアドレスの後処理（OCR誤認識を補正）する関数です
    private fun postProcessEmail(email: String): String {
        // まず全角＠が残っていたら半角に統一します
        val normalized = email.replace('＠', '@')

        val atIndex = normalized.indexOf('@')
        if (atIndex < 0) return normalized

        var local = normalized.substring(0, atIndex)
        var domain = normalized.substring(atIndex + 1).lowercase()

        // ローカルパート先頭にメールラベルが混入していた場合は除去します
        // 例: "e-mailkobe" → "kobe", "mailuser" → "user"
        local = removeEmailLabelPrefix(local)
        if (local.isBlank()) return normalized // 除去後に空になる場合は諦めます

        // ドメイン末尾のゴミ文字除去: 既知のサフィックスで終わるまでトリムします
        domain = trimDomainSuffix(domain)

        // ドメイン側のみ OCR 誤認識を補正します
        domain = correctOcrDigitsInWordSegments(domain, splitChar = '.')

        return "$local@$domain"
    }

    // ローカルパートの先頭にラベル文字列が混入している場合に取り除くヘルパーです
    // "e-mailkobe" → "kobe", "emailuser" → "user"
    // ラベルを除去した残りが有効なローカルパート文字のみの場合だけ適用します
    private fun removeEmailLabelPrefix(local: String): String {
        val labelPrefixes = listOf("e-mail", "email", "e mail", "mail", "メール", "アドレス")
        for (prefix in labelPrefixes.sortedByDescending { it.length }) {
            if (local.length > prefix.length && local.startsWith(prefix, ignoreCase = true)) {
                val remainder = local.substring(prefix.length).trimStart('-', '_', '.', ' ')
                if (remainder.isNotBlank() &&
                    remainder.matches(Regex("[A-Za-z0-9._%+\\-]+"))) {
                    return remainder
                }
            }
        }
        return local
    }

    // ====================================================================
    // OCR 文字/数字 誤認識補正（s↔5, o↔0, l↔1）
    // ====================================================================

    // ドット区切り（またはハイフン区切り）の各セグメントに補正を適用します
    // ドメイン用: splitChar = '.'  ローカルパート用: splitChar = '.'
    private fun correctOcrDigitsInWordSegments(text: String, splitChar: Char): String {
        return text.split(splitChar).joinToString(splitChar.toString()) { dotSegment ->
            // ハイフン区切りをさらに分割して個別に補正します
            dotSegment.split('-').joinToString("-") { seg ->
                correctOcrDigitsInSegment(seg)
            }
        }
    }

    // 1セグメント内の数字誤認識を補正します
    //
    // 補正方針（保守的ルール）:
    //   文字数 > 数字数 のセグメントに限り補正を試みます
    //   （例: "5amoto" → 文字5, 数字1 → 補正対象）
    //   （例: "abc123" → 文字3, 数字3 → 補正しない）
    //   （例: "123"    → 文字0, 数字3 → 補正しない）
    //
    // 各数字の補正条件:
    //   '0' → 'o': 前後のどちらかが文字（隣接コンテキスト）
    //   '5' → 's': セグメント先頭かつ次が文字、または両隣が文字
    //   '1' → 'l': 両隣が文字（最も保守的）
    private fun correctOcrDigitsInSegment(segment: String): String {
        if (segment.isEmpty()) return segment

        val letterCount = segment.count { it.isLetter() }
        val digitCount  = segment.count { it.isDigit()  }

        // 文字が数字以下なら補正リスクが高いのでそのまま返します
        if (letterCount <= digitCount) return segment

        val sb = StringBuilder(segment.length)
        for (i in segment.indices) {
            val ch          = segment[i]
            val prevIsLetter = i > 0                    && segment[i - 1].isLetter()
            val nextIsLetter = i < segment.length - 1   && segment[i + 1].isLetter()
            val isFirst      = i == 0
            val isLast       = i == segment.length - 1

            sb.append(when (ch) {
                // 0 → o: 前後どちらかが文字であれば補正
                '0' -> if (prevIsLetter || nextIsLetter) 'o' else ch

                // 5 → s: 先頭+次が文字、または両隣が文字、または末尾+前が文字
                '5' -> if ((isFirst && nextIsLetter) ||
                    (prevIsLetter && nextIsLetter) ||
                    (isLast && prevIsLetter)) 's' else ch

                // 1 → l: 両隣が文字（最も誤補正リスクが低い条件）
                '1' -> if (prevIsLetter && nextIsLetter) 'l' else ch

                else -> ch
            })
        }
        return sb.toString()
    }

    // ドメイン末尾の認識されがちなゴミ文字を取り除く関数です
    private fun trimDomainSuffix(domain: String): String {
        // 既知のサフィックスで終わっていればそのまま返します
        if (commonEmailDomainSuffixes.any { domain.endsWith(it) }) return domain

        // サフィックスが含まれているならその位置でカットします
        for (suffix in commonEmailDomainSuffixes.sortedByDescending { it.length }) {
            val idx = domain.indexOf(suffix)
            if (idx >= 0) {
                return domain.substring(0, idx + suffix.length)
            }
        }
        return domain
    }

    // ====================================================================
    // 電話番号抽出（TEL / FAX ラベル対応 + 括弧付き書式対応）
    // ====================================================================

    // TEL / 電話系ラベルキーワードです
    private val telLabelKeywords = listOf(
        "TEL", "Tel", "tel", "TEL.", "Tel.",
        "電話", "電話番号", "携帯", "携帯電話",
        "Phone", "PHONE", "Mobile", "MOBILE", "Cell", "CELL"
    )

    // FAX系ラベルキーワードです
    private val faxLabelKeywords = listOf(
        "FAX", "Fax", "fax", "FAX.", "Fax.", "Ｆ．Ａ．Ｘ", "ＦＡＸ",
        "ファックス", "ファクシミリ", "ファクス"
    )

    // 括弧付き市外局番を正規化する関数です
    // 例: (078)361-2111 → 078-361-2111
    private fun normalizeParenthesizedPhone(text: String): String {
        return text.replace(Regex("\\((0\\d{1,4})\\)\\s?")) { match ->
            match.groupValues[1] + "-"
        }
    }

    // 1テキストから電話番号をすべて抽出する関数です（括弧書式を正規化してから検索）
    private fun extractPhonesFromText(text: String): List<String> {
        val normalized = normalizeParenthesizedPhone(text)
        val regex = Regex("(\\+81[- .]?)?0\\d{1,4}[- .]?\\d{1,4}[- .]?\\d{3,4}")
        return regex.findAll(normalized)
            .map { it.value.trim() }
            .distinct()
            .mapNotNull { normalizeAndValidatePhone(it) }
            .toList()
    }

    // TEL / FAX ラベルを考慮して電話番号を分類する関数です
    // 戻り値: Pair（TEL番号リスト, FAX番号 or null）
    private fun findPhoneNumbersWithLabels(rawText: String, lines: List<OcrLine>): Pair<List<String>, String?> {
        val telNumbers = mutableListOf<String>()
        var faxNumber: String? = null
        val assigned = mutableSetOf<String>()

        // --- 1. 行ごとにラベルを見てTEL/FAXを分類します ---
        for (line in lines) {
            val text = line.text
            val isFax = faxLabelKeywords.any { kw -> text.contains(kw, ignoreCase = true) }
            val phones = extractPhonesFromText(text)

            for (phone in phones) {
                if (phone in assigned) continue
                assigned.add(phone)
                if (isFax && faxNumber == null) {
                    faxNumber = phone
                } else {
                    telNumbers.add(phone)
                }
            }
        }

        // --- 2. 全文からラベルなしの残りを補完します ---
        val allPhones = extractPhonesFromText(rawText)
        for (phone in allPhones) {
            if (phone !in assigned) {
                assigned.add(phone)
                telNumbers.add(phone)
            }
        }

        // 携帯番号（080/090/070）を先頭に、固定電話をその後ろに並べます
        // phone1（携帯電話フィールド）に優先的に入るようにするためです
        val sorted = telNumbers.distinct().sortedByDescending { isMobileNumber(it) }
        return Pair(sorted, faxNumber)
    }

    // ====================================================================
    // URL抽出
    // ====================================================================

    // URL候補を抽出する関数です
    private fun findUrl(text: String): String? {
        val regex = Regex("(https?://[\\w./?=&%#\\-]+)|(www\\.[\\w./?=&%#\\-]+)")
        return regex.find(text)?.value
    }

    // 名前の前置きラベルとして名刺によく現れる表記です
    private val nameLabelKeywords = listOf(
        "氏名", "お名前", "名前",
        "Name", "NAME", "name",
        "ご担当者", "担当者"
    )

    // ====================================================================
    // 役職・会社・名前・住所の抽出
    // ====================================================================

    // 役職候補を探す関数です
    private fun findTitleCandidate(lines: List<OcrLine>): String? {
        return lines
            .map { line -> line to scoreTitleCandidate(line) }
            .filter { (_, score) -> score > 0 }
            .sortedByDescending { (_, score) -> score }
            .firstOrNull()
            ?.first
            ?.text
    }

    // 会社名候補を探す関数です
    private fun findCompanyCandidate(lines: List<OcrLine>): String? {
        val directMatch = lines
            .map { line -> line to scoreCompanyCandidate(line) }
            .filter { (_, score) -> score >= 250 }
            .sortedByDescending { (_, score) -> score }
            .firstOrNull()

        if (directMatch != null) return directMatch.first.text

        val fallback = lines
            .filter { line ->
                val text = line.text
                text.length in 4..40 &&
                        !looksLikeEmail(text) &&
                        !looksLikePhone(text) &&
                        !looksLikeUrl(text) &&
                        !looksLikeAddress(text) &&
                        !containsTitleKeyword(text)
            }
            .sortedByDescending { line -> scoreCompanyFallback(line) }
            .firstOrNull()

        return fallback?.text
    }

    // 名前候補を探す関数です（多段階戦略）
    private fun findNameCandidate(
        lines: List<OcrLine>,
        emailCandidate: String?,
        phoneCandidates: List<String>,
        urlCandidate: String?,
        companyCandidate: String?,
        titleCandidate: String?
    ): String? {

        // --- 戦略0: ラベル先行探索（"氏名:", "Name:" など）---
        val labelGuided = findNameByLabel(lines)
        if (labelGuided != null) return labelGuided

        // --- 戦略1: フリガナ行に隣接する行を優先 ---
        val furiganaGuided = findNameByFurigana(lines, companyCandidate)
        if (furiganaGuided != null) return furiganaGuided

        // --- 戦略2: スコアリングで最良候補を選ぶ ---
        val excluded = buildSet<String> {
            if (emailCandidate != null) add(emailCandidate)
            if (urlCandidate != null) add(urlCandidate)
            if (companyCandidate != null) add(companyCandidate)
            if (titleCandidate != null) add(titleCandidate)
            addAll(phoneCandidates)
        }

        val candidates = lines
            .filter { line ->
                val text = line.text
                if (text in excluded) return@filter false
                if (!isPlausibleNameText(text)) return@filter false
                if (looksLikeEmail(text)) return@filter false
                if (looksLikePhone(text)) return@filter false
                if (looksLikeUrl(text)) return@filter false
                if (looksLikeAddress(text)) return@filter false
                if (containsCompanyKeyword(text)) return@filter false
                if (containsTitleKeyword(text)) return@filter false
                // 文字数・数字・記号の制限
                if (text.length < 2 || text.length > 16) return@filter false
                if (text.count { it.isDigit() } >= 2) return@filter false
                if (text.count { !it.isLetterOrDigit() && !it.isWhitespace() } >= 3) return@filter false
                true
            }
            .sortedByDescending { line -> scoreNameCandidate(line, lines) }

        return candidates.firstOrNull()?.text
    }

    // ラベル（氏名: / Name: など）を手がかりに名前を探す関数です
    private fun findNameByLabel(lines: List<OcrLine>): String? {
        for (i in lines.indices) {
            val text = lines[i].text
            val hasLabel = nameLabelKeywords.any { kw -> text.contains(kw, ignoreCase = true) }
            if (!hasLabel) continue

            // ① 同じ行の区切り文字（: ：）以降を名前として取得します
            val sepIdx = text.indexOfFirst { it == ':' || it == '：' }
            if (sepIdx >= 0) {
                val after = text.substring(sepIdx + 1).trim()
                if (after.length in 2..14 &&
                    isPlausibleNameText(after) &&
                    !looksLikeEmail(after) && !looksLikePhone(after)) {
                    return after
                }
            }

            // ② 次の行を名前として取得します
            if (i + 1 < lines.size) {
                val next = lines[i + 1].text.trim()
                if (next.length in 2..14 &&
                    isPlausibleNameText(next) &&
                    !looksLikeEmail(next) && !looksLikePhone(next) &&
                    !looksLikeUrl(next) && !looksLikeAddress(next)) {
                    return next
                }
            }
        }
        return null
    }

    // フリガナ行（ひらがな・カタカナのみ）の隣にある漢字行を名前として返す関数です
    // 日本語名刺では「フリガナ → 氏名」または「氏名 → フリガナ」の順序が多いです
    private fun findNameByFurigana(lines: List<OcrLine>, companyCandidate: String?): String? {
        for (i in lines.indices) {
            if (!looksLikeFurigana(lines[i].text)) continue

            // フリガナの前後行を候補とします
            for (adjIdx in listOf(i + 1, i - 1)) {
                if (adjIdx !in lines.indices) continue
                val adjText = lines[adjIdx].text
                if (adjText == companyCandidate) continue
                if (adjText.length !in 2..14) continue
                if (!isPlausibleNameText(adjText)) continue
                if (looksLikeEmail(adjText) || looksLikePhone(adjText) ||
                    looksLikeUrl(adjText) || looksLikeAddress(adjText) ||
                    containsCompanyKeyword(adjText)) continue
                return adjText
            }
        }
        return null
    }

    // 名前候補のスコアを計算する関数です
    private fun scoreNameCandidate(line: OcrLine, lines: List<OcrLine>): Int {
        val text = line.text
        var score = 0

        // フォントの高さ（大きい文字 = 重要）を最重視します
        score += line.height * 10

        // 位置による補正（上端が近すぎる場合は少しペナルティ）
        // ロゴ・社名が最上段に来ることが多いため、最上位行は名前ではない可能性が高い
        if (line.top < 30) score -= 150

        // 日本語名前パターン（漢字主体で短い → 強いボーナス）
        if (looksLikeJapaneseName(text)) score += 600

        // ローマ字名前パターン
        if (looksLikeRomajiName(text)) score += 300

        // 漢字・かなの文字数ボーナス
        score += countJapaneseChars(text) * 18

        // フリガナ行が隣接しているか（隣接フリガナ = 強い名前シグナル）
        val lineIndex = lines.indexOf(line)
        val prevLine = if (lineIndex > 0) lines[lineIndex - 1] else null
        val nextLine = if (lineIndex < lines.size - 1) lines[lineIndex + 1] else null
        if (prevLine != null && looksLikeFurigana(prevLine.text)) score += 700
        if (nextLine != null && looksLikeFurigana(nextLine.text)) score += 700

        // 姓名の間にスペースがある（"田中 太郎" 形式）
        val parts = text.trim().split(Regex("[ \u3000]")).filter { it.isNotBlank() }
        if (parts.size == 2 && parts.all { it.length in 1..5 }) score += 200

        // 長すぎる場合のペナルティ
        if (text.length >= 10) score -= 120
        if (text.length >= 13) score -= 250

        return score
    }

    // フリガナ行（ひらがな・カタカナのみで構成）かどうかを判定する関数です
    private fun looksLikeFurigana(text: String): Boolean {
        val stripped = text.replace(" ", "").replace("\u3000", "")
        if (stripped.length < 2 || stripped.length > 14) return false
        return stripped.all { char ->
            val code = char.code
            // ひらがな、カタカナ、中黒、長音符を許容します
            (code in 0x3040..0x30FF) || char == '・' || char == 'ー' || char == '='
        }
    }

    // 日本語名前らしいか判定する関数です（漢字・かな主体で短い）
    private fun looksLikeJapaneseName(text: String): Boolean {
        val normalized = text.replace("\u3000", " ").trim()
        val parts = normalized.split(" ").filter { it.isNotBlank() }
        if (parts.size > 3) return false
        val combined = parts.joinToString("")
        if (combined.length < 2 || combined.length > 8) return false
        val japCount = combined.count { char ->
            val code = char.code
            (code in 0x3040..0x30FF) || (code in 0x4E00..0x9FFF)
        }
        // 80%以上が日本語文字であれば名前とみなします
        return japCount >= combined.length * 0.8
    }

    // ローマ字名前らしいか判定する関数です（アルファベットのみ、1〜3語）
    private fun looksLikeRomajiName(text: String): Boolean {
        val normalized = text.trim()
        if (normalized.length < 3 || normalized.length > 20) return false
        val parts = normalized.split(" ").filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.size > 3) return false
        // 全パートがアルファベットのみで構成され、少なくとも1つが大文字始まり
        return parts.all { part -> part.all { it.isLetter() } } &&
                parts.any { it[0].isUpperCase() }
    }

    private fun isPlausibleNameText(text: String): Boolean {
        val normalized = text.trim()
        if (normalized.length !in 2..16) return false
        if (looksLikeStandaloneTitleText(normalized)) return false
        return true
    }

    private fun looksLikeStandaloneTitleText(text: String): Boolean {
        val normalized = text.replace("\u3000", " ").trim()
        if (normalized.isEmpty()) return false

        if (strongTitleKeywords.any { keyword ->
                normalized.equals(keyword, ignoreCase = true)
            }) {
            return true
        }

        if (weakTitleKeywords.any { keyword ->
                normalized.equals(keyword, ignoreCase = true)
            }) {
            return true
        }

        val compact = normalized.replace(" ", "")
        val genericStandaloneTitles = listOf(
            "営業", "営業部", "営業課", "営業担当",
            "担当", "企画", "企画部", "企画担当",
            "開発", "開発部", "開発担当",
            "設計", "設計部", "設計室",
            "技術", "技術部", "技術担当",
            "広報", "広報部", "総務", "人事", "経理"
        )
        return genericStandaloneTitles.any { compact == it }
    }

    // ====================================================================
    // 判定ヘルパー
    // ====================================================================

    // メールっぽいか判定する関数です
    // @/＠ を含む行、またはメールラベルキーワードを含む行を対象にします
    private fun looksLikeEmail(text: String): Boolean {
        if (text.contains('@') || text.contains('＠')) return true
        // "email:", "メール:" などのラベルが行に含まれている場合もメール行とみなします
        if (emailLabelKeywords.any { kw -> text.contains(kw, ignoreCase = true) }) return true
        return false
    }

    // 携帯電話番号（080/090/070始まり）か判定する関数です
    private fun isMobileNumber(phone: String): Boolean {
        val digits = phone.filter { it.isDigit() }
        return digits.startsWith("090") || digits.startsWith("080") || digits.startsWith("070")
    }

    // 電話っぽいか判定する関数です（括弧付き書式も判定します）
    private fun looksLikePhone(text: String): Boolean {
        val normalized = normalizeParenthesizedPhone(text)
        val regex = Regex("(\\+81[- ]?)?0\\d{1,4}[- ]?\\d{1,4}[- ]?\\d{3,4}")
        return regex.containsMatchIn(normalized)
    }

    // URLっぽいか判定する関数です
    private fun looksLikeUrl(text: String): Boolean {
        return text.contains("http", ignoreCase = true) ||
                text.contains("www.", ignoreCase = true) ||
                text.contains(".co.jp", ignoreCase = true) ||
                text.contains(".com", ignoreCase = true) ||
                text.contains(".jp", ignoreCase = true) ||
                text.contains(".net", ignoreCase = true)
    }

    // 住所っぽいかをざっくり判定する関数です
    private fun looksLikeAddress(text: String): Boolean {
        if (containsPostalCode(text)) return true
        val strongHits = strongAddressKeywords.count { keyword -> text.contains(keyword) }
        val weakHits = weakAddressKeywords.count { keyword -> text.contains(keyword) }
        return strongHits >= 1 || weakHits >= 2 || containsFloorExpression(text)
    }

    // 会社キーワードを含むか判定する関数です
    private fun containsCompanyKeyword(text: String): Boolean {
        return strongCompanyKeywords.any { keyword ->
            text.contains(keyword, ignoreCase = true)
        } || weakCompanyKeywords.count { keyword ->
            text.contains(keyword, ignoreCase = true)
        } >= 2
    }

    // 役職キーワードを含むか判定する関数です
    private fun containsTitleKeyword(text: String): Boolean {
        return strongTitleKeywords.any { keyword ->
            text.contains(keyword, ignoreCase = true)
        } || weakTitleKeywords.count { keyword ->
            text.contains(keyword, ignoreCase = true)
        } >= 2
    }

    // 日本語文字数をざっくり数える関数です
    private fun countJapaneseChars(text: String): Int {
        return text.count { char ->
            val code = char.code
            (code in 0x3040..0x30FF) || (code in 0x4E00..0x9FFF)
        }
    }

    // ====================================================================
    // 電話番号の正規化・フォーマット
    // ====================================================================

    // 電話番号を正規化して妥当なら返す関数です
    private fun normalizeAndValidatePhone(phone: String): String? {
        val digits = phone.filter { it.isDigit() }

        val normalizedDigits = when {
            digits.startsWith("81") && digits.length >= 11 -> {
                "0" + digits.removePrefix("81")
            }
            else -> digits
        }

        if (
            normalizedDigits.startsWith("090") ||
            normalizedDigits.startsWith("080") ||
            normalizedDigits.startsWith("070")
        ) {
            if (normalizedDigits.length != 11) return null
        }

        if (normalizedDigits.length !in 10..11) return null

        return formatPhoneNumber(normalizedDigits)
    }

    // 電話番号を見やすい形に整える関数です
    private fun formatPhoneNumber(digits: String): String {
        if (
            digits.length == 11 &&
            (digits.startsWith("090") || digits.startsWith("080") || digits.startsWith("070"))
        ) {
            return "${digits.substring(0, 3)}-${digits.substring(3, 7)}-${digits.substring(7, 11)}"
        }
        return digits
    }

    // ====================================================================
    // 住所抽出
    // ====================================================================

    // 住所候補を探す関数です
    private fun findAddressCandidate(lines: List<OcrLine>): String? {
        // 郵便番号を含む行を最優先します
        val postalMatch = lines.firstOrNull { line ->
            containsPostalCode(line.text)
        }

        if (postalMatch != null) {
            return postalMatch.text
        }

        return lines
            .filter { line ->
                looksLikeAddressStrong(line.text)
            }
            .sortedByDescending { line ->
                scoreAddressCandidate(line.text)
            }
            .firstOrNull()
            ?.text
    }

    // 郵便番号を含むか判定する関数です
    private fun containsPostalCode(text: String): Boolean {
        val regex = Regex("〒?\\d{3}[- ]?\\d{4}")
        return regex.containsMatchIn(text)
    }

    // 強めに住所っぽいか判定する関数です
    private fun looksLikeAddressStrong(text: String): Boolean {
        val strongHits = strongAddressKeywords.count { keyword -> text.contains(keyword) }
        val weakHits = weakAddressKeywords.count { keyword -> text.contains(keyword) }
        return containsPostalCode(text) || strongHits >= 2 || (strongHits >= 1 && weakHits >= 1) || weakHits >= 3 || containsFloorExpression(text)
    }

    // 住所候補のスコアを計算する関数です
    private fun scoreAddressCandidate(text: String): Int {
        var score = 0
        if (containsPostalCode(text)) score += 1000
        score += strongAddressKeywords.count { keyword -> text.contains(keyword) } * 140
        score += weakAddressKeywords.count { keyword -> text.contains(keyword) } * 60
        if (containsFloorExpression(text)) score += 80
        score += text.length * 2
        return score
    }

    private fun scoreTitleCandidate(line: OcrLine): Int {
        val text = line.text
        if (looksLikeEmail(text) || looksLikePhone(text) || looksLikeUrl(text)) return Int.MIN_VALUE

        var score = 0
        score += strongTitleKeywords.sumOf { keyword ->
            if (text.contains(keyword, ignoreCase = true)) 280 else 0
        }
        score += weakTitleKeywords.sumOf { keyword ->
            if (text.contains(keyword, ignoreCase = true)) 90 else 0
        }
        score += line.height * 3
        score -= line.top / 25

        if (containsCompanyKeyword(text)) score -= 220
        if (looksLikeAddress(text)) score -= 180
        if (text.length > 28) score -= 120
        if (text.count { it.isDigit() } >= 3) score -= 120

        return score
    }

    private fun scoreCompanyCandidate(line: OcrLine): Int {
        val text = line.text
        if (looksLikeEmail(text) || looksLikePhone(text) || looksLikeUrl(text)) return Int.MIN_VALUE

        var score = 0
        score += strongCompanyKeywords.sumOf { keyword ->
            if (text.contains(keyword, ignoreCase = true)) 320 else 0
        }
        score += weakCompanyKeywords.sumOf { keyword ->
            if (text.contains(keyword, ignoreCase = true)) 80 else 0
        }
        score += line.height * 4
        score -= line.top / 18

        if (containsPostalCode(text)) score -= 300
        if (looksLikeAddress(text)) score -= 180
        if (containsTitleKeyword(text)) score -= 150
        if (text.length > 45) score -= 120

        return score
    }

    private fun scoreCompanyFallback(line: OcrLine): Int {
        var score = line.height * 2 - (line.top / 20)
        if (countJapaneseChars(line.text) >= 4) score += 60
        if (line.text.length in 6..24) score += 80
        if (containsPostalCode(line.text) || containsFloorExpression(line.text)) score -= 220
        return score
    }

    private fun containsFloorExpression(text: String): Boolean {
        return Regex("\\d+\\s*(f|F|階)").containsMatchIn(text)
    }
}

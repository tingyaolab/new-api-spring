package com.tingyao.ai.newapi.domain.relay.helper.token;

import com.tingyao.ai.newapi.domain.relay.helper.token.model.RelayTokenEstimationWeights;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 按 Go service/token_estimator.go 估算上游缺失的输出 token。 */
@Component
public class RelayOutputTokenEstimator {

    private static final RelayTokenEstimationWeights GEMINI_WEIGHTS = new RelayTokenEstimationWeights(
            1.15d, 2.8d, 0.68d, 0.38d, 1.05d, 1.2d, 2.5d, 1.08d, 1.15d, 0.2d);
    private static final RelayTokenEstimationWeights CLAUDE_WEIGHTS = new RelayTokenEstimationWeights(
            1.13d, 1.63d, 1.21d, 0.4d, 4.52d, 1.26d, 2.82d, 2.6d, 0.89d, 0.39d);
    private static final RelayTokenEstimationWeights OPENAI_WEIGHTS = new RelayTokenEstimationWeights(
            1.02d, 1.55d, 0.85d, 0.4d, 2.68d, 1.0d, 2.0d, 2.12d, 0.5d, 0.42d);
    // 与 Go 中 isMathSymbol 和 isURLDelim 的字符集合保持一致。
    private static final String MATH_SYMBOLS =
            "∑∫∂√∞≤≥≠≈±×÷∈∉∋∌⊂⊃⊆⊇∪∩∧∨¬∀∃∄∅∆∇∝∟∠∡∢°′″‴⁺⁻⁼⁽⁾ⁿ₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎²³¹⁴⁵⁶⁷⁸⁹⁰";
    private static final String URL_DELIMITERS = "/:?&=;#%";

    public int estimateByModel(String model, String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        RelayTokenEstimationWeights weights = resolveWeights(model);
        double tokenCount = 0d;
        int previousWordType = 0;
        for (int offset = 0; offset < text.length(); ) {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);

            // 空白会切断单词，换行和制表符使用更高的独立权重。
            if (isWhitespace(codePoint)) {
                previousWordType = 0;
                tokenCount += isNewlineOrTab(codePoint) ? weights.getNewline() : weights.getSpace();
                continue;
            }
            if (isCjk(codePoint)) {
                // Go unicode.Han、日文和韩文均按单字符估算。
                previousWordType = 0;
                tokenCount += weights.getCjk();
                continue;
            }
            if (isEmoji(codePoint)) {
                // Emoji 会打断周边文本 token，使用供应商独立倍率。
                previousWordType = 0;
                tokenCount += weights.getEmoji();
                continue;
            }
            if (Character.isLetter(codePoint) || isNumber(codePoint)) {
                // 字母和数字类型切换时开始新的 token 段。
                int wordType = isNumber(codePoint) ? 2 : 1;
                if (previousWordType == 0 || previousWordType != wordType) {
                    tokenCount += wordType == 2 ? weights.getNumber() : weights.getWord();
                    previousWordType = wordType;
                }
                continue;
            }
            previousWordType = 0;
            // 非文本字符按数学、URL、邮箱和普通符号细分。
            tokenCount += resolveSymbolWeight(codePoint, weights);
        }
        return (int) Math.ceil(tokenCount);
    }

    private RelayTokenEstimationWeights resolveWeights(String model) {
        String normalizedModel = model == null ? "" : model.toLowerCase(Locale.ROOT);
        if (normalizedModel.contains("gemini")) {
            return GEMINI_WEIGHTS;
        }
        if (normalizedModel.contains("claude")) {
            return CLAUDE_WEIGHTS;
        }
        return OPENAI_WEIGHTS;
    }

    private boolean isWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private boolean isNewlineOrTab(int codePoint) {
        return codePoint == '\n' || codePoint == '\t';
    }

    private boolean isCjk(int codePoint) {
        return Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN
                || (codePoint >= 0x3040 && codePoint <= 0x30FF)
                || (codePoint >= 0xAC00 && codePoint <= 0xD7A3);
    }

    private boolean isNumber(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.DECIMAL_DIGIT_NUMBER
                || type == Character.LETTER_NUMBER
                || type == Character.OTHER_NUMBER;
    }

    private boolean isEmoji(int codePoint) {
        return (codePoint >= 0x1F300 && codePoint <= 0x1F9FF)
                || (codePoint >= 0x2600 && codePoint <= 0x26FF)
                || (codePoint >= 0x2700 && codePoint <= 0x27BF)
                || (codePoint >= 0x1FA00 && codePoint <= 0x1FAFF);
    }

    private double resolveSymbolWeight(int codePoint, RelayTokenEstimationWeights weights) {
        if (isMathSymbol(codePoint)) {
            return weights.getMathSymbol();
        }
        if (codePoint == '@') {
            return weights.getAtSign();
        }
        if (URL_DELIMITERS.indexOf(codePoint) >= 0) {
            return weights.getUrlDelimiter();
        }
        return weights.getSymbol();
    }

    private boolean isMathSymbol(int codePoint) {
        return MATH_SYMBOLS.indexOf(codePoint) >= 0
                || (codePoint >= 0x2200 && codePoint <= 0x22FF)
                || (codePoint >= 0x2A00 && codePoint <= 0x2AFF)
                || (codePoint >= 0x1D400 && codePoint <= 0x1D7FF);
    }
}

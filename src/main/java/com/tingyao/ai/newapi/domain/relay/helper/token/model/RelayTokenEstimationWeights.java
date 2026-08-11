package com.tingyao.ai.newapi.domain.relay.helper.token.model;

/** Go 本地 token 回退估算使用的字符类别权重。 */
public class RelayTokenEstimationWeights {

    // 拉丁单词和连续数字的起始权重。
    private final double word;
    private final double number;
    // CJK 字符与普通符号按单字符计量。
    private final double cjk;
    private final double symbol;
    // 数学、URL、邮箱、表情与空白符使用独立权重。
    private final double mathSymbol;
    private final double urlDelimiter;
    private final double atSign;
    private final double emoji;
    private final double newline;
    private final double space;

    public RelayTokenEstimationWeights(double word,
                                       double number,
                                       double cjk,
                                       double symbol,
                                       double mathSymbol,
                                       double urlDelimiter,
                                       double atSign,
                                       double emoji,
                                       double newline,
                                       double space) {
        this.word = word;
        this.number = number;
        this.cjk = cjk;
        this.symbol = symbol;
        this.mathSymbol = mathSymbol;
        this.urlDelimiter = urlDelimiter;
        this.atSign = atSign;
        this.emoji = emoji;
        this.newline = newline;
        this.space = space;
    }

    public double getWord() {
        return word;
    }

    public double getNumber() {
        return number;
    }

    public double getCjk() {
        return cjk;
    }

    public double getSymbol() {
        return symbol;
    }

    public double getMathSymbol() {
        return mathSymbol;
    }

    public double getUrlDelimiter() {
        return urlDelimiter;
    }

    public double getAtSign() {
        return atSign;
    }

    public double getEmoji() {
        return emoji;
    }

    public double getNewline() {
        return newline;
    }

    public double getSpace() {
        return space;
    }
}

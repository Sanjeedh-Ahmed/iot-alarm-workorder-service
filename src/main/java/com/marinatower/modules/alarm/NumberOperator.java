package com.marinatower.modules.alarm;

/**
 * The comparisons a rule can use: reading value [operator] threshold.
 * Same idea as NumberOperators in facilio-framework. A rule stores the symbol, e.g. ">".
 */
public enum NumberOperator {

    GREATER_THAN(">", "above"),
    GREATER_THAN_EQUAL(">=", "at or above"),
    LESS_THAN("<", "below"),
    LESS_THAN_EQUAL("<=", "at or below"),
    EQUALS("=", "equal to"),
    NOT_EQUALS("!=", "not equal to");

    private final String symbol;
    private final String description;

    NumberOperator(String symbol, String description) {
        this.symbol = symbol;
        this.description = description;
    }

    public String getSymbol() {
        return symbol;
    }

    /** For alarm messages: "temperature 29.4 is above 28". */
    public String getDescription() {
        return description;
    }

    /** @return true if "value [operator] threshold" holds, e.g. 29.4 > 28 */
    public boolean evaluate(double value, double threshold) {
        switch (this) {
            case GREATER_THAN:
                return value > threshold;
            case GREATER_THAN_EQUAL:
                return value >= threshold;
            case LESS_THAN:
                return value < threshold;
            case LESS_THAN_EQUAL:
                return value <= threshold;
            case EQUALS:
                return value == threshold;
            case NOT_EQUALS:
                return value != threshold;
            default:
                return false;
        }
    }

    /** @return the operator for a symbol such as ">", or null if the symbol is unknown */
    public static NumberOperator getOperator(String symbol) {
        for (NumberOperator operator : values()) {
            if (operator.getSymbol().equals(symbol)) {
                return operator;
            }
        }
        return null;
    }

    /** Every symbol, for error messages: ">, >=, <, <=, =, !=". */
    public static String getAllSymbols() {
        StringBuilder symbols = new StringBuilder();
        for (NumberOperator operator : values()) {
            if (symbols.length() > 0) {
                symbols.append(", ");
            }
            symbols.append(operator.getSymbol());
        }
        return symbols.toString();
    }
}

package com.threadtrace.common.error;

public class DomainRuleViolationException extends RuntimeException {
    private final String ruleCode;

    public DomainRuleViolationException(String ruleCode, String message) {
        super(message);
        this.ruleCode = ruleCode;
    }

    public String getRuleCode() {
        return ruleCode;
    }
}

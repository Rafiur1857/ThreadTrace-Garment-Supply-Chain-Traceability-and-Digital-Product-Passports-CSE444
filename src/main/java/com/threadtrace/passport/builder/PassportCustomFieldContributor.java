package com.threadtrace.passport.builder;

import com.threadtrace.lineage.composite.LineageNode;

import java.util.Map;

/**
 * Requirement QA5 (Adaptability): Allows adding a new passport field without editing
 * the lineage or mass-balance code. Any Spring bean implementing this interface
 * contributes additional fields into DigitalProductPassportBuilder automatically.
 */
public interface PassportCustomFieldContributor {

    Map<String, Object> contributeFields(LineageNode rootLineageNode);
}

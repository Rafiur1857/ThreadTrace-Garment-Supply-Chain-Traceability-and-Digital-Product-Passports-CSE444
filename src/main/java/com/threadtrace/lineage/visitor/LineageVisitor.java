package com.threadtrace.lineage.visitor;

import com.threadtrace.lineage.composite.CompositeTransformedLotNode;
import com.threadtrace.lineage.composite.LeafSourceLotNode;

/**
 * GoF Design Pattern #2: Visitor Pattern (Serves FR4, FR6, QA5).
 * Allows adding new roll-up calculations (footprint, certified claims, hash verification,
 * or future passport metrics) across the lineage tree without modifying LineageNode classes.
 */
public interface LineageVisitor<T> {

    T visitLeaf(LeafSourceLotNode leafNode);

    T visitComposite(CompositeTransformedLotNode compositeNode);
}

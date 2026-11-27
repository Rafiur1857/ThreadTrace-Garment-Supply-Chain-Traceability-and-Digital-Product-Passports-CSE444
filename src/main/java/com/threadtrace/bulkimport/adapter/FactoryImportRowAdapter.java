package com.threadtrace.bulkimport.adapter;

import java.io.InputStream;
import java.util.List;

/**
 * GoF Design Pattern #5: Adapter Pattern — Target Interface (Serves FR9).
 * Converts heterogeneous factory file exports (CSV cutting reports vs Excel packing lists)
 * into a uniform list of CanonicalLotImportRow records for Spring Batch validation.
 */
public interface FactoryImportRowAdapter {

    String getSupportedFormat();

    List<CanonicalLotImportRow> parseRows(InputStream inputStream);
}

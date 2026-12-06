package org.apache.poi.util;

import org.apache.poi.common.usermodel.GenericRecord;

/** Minimal diagnostic output for POI records. The desktop writer requires AWT graphics. */
public final class GenericRecordJsonWriter {
    private GenericRecordJsonWriter() {}

    public static String marshal(GenericRecord record) {
        return marshal(record, false);
    }

    public static String marshal(GenericRecord record, boolean withComments) {
        return "{\"type\":\"" + record.getClass().getSimpleName() + "\"}";
    }
}

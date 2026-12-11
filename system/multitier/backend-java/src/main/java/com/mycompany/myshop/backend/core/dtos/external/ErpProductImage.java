package com.mycompany.myshop.backend.core.dtos.external;

import java.util.Arrays;
import java.util.Objects;

/** A product photo as the ERP serves it: the raw bytes and their content type (e.g. image/jpeg). */
public record ErpProductImage(byte[] content, String contentType) {

    @Override
    public boolean equals(Object other) {
        return other instanceof ErpProductImage image
                && Arrays.equals(content, image.content)
                && Objects.equals(contentType, image.contentType);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(content) + Objects.hashCode(contentType);
    }

    @Override
    public String toString() {
        return "ErpProductImage[content=" + (content == null ? "null" : content.length + " bytes")
                + ", contentType=" + contentType + "]";
    }
}

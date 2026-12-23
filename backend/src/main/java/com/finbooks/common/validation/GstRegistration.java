package com.finbooks.common.validation;

/**
 * Anything with a GSTIN and a GST state code. Records get these methods for free from
 * their components (a record "String gstin" already has gstin()), so a request record
 * only has to say "implements GstRegistration".
 */
public interface GstRegistration {

    String gstin();

    String stateCode();
}

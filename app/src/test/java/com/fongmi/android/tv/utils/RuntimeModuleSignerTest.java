package com.fongmi.android.tv.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.github.catvod.utils.RuntimeModule;

import org.junit.Test;

import java.util.Set;

public class RuntimeModuleSignerTest {

    private static final String HOST = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String UPSTREAM = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    private static final String OTHER = "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc";

    @Test
    public void acceptsExactHostSignerMatch() {
        assertTrue(RuntimeModule.isTrustedSigner(Set.of(HOST), Set.of(HOST), Set.of(UPSTREAM)));
    }

    @Test
    public void acceptsTrustedUpstreamSignerWhenHostDiffers() {
        assertTrue(RuntimeModule.isTrustedSigner(Set.of(HOST), Set.of(UPSTREAM), Set.of(UPSTREAM)));
    }

    @Test
    public void rejectsUnknownSigner() {
        assertFalse(RuntimeModule.isTrustedSigner(Set.of(HOST), Set.of(OTHER), Set.of(UPSTREAM)));
    }

    @Test
    public void rejectsMultiSignerContainingTrustedCert() {
        assertFalse(RuntimeModule.isTrustedSigner(Set.of(HOST), Set.of(UPSTREAM, OTHER), Set.of(UPSTREAM)));
    }

    @Test
    public void rejectsNullOrEmptyActualSigners() {
        assertFalse(RuntimeModule.isTrustedSigner(Set.of(HOST), null, Set.of(UPSTREAM)));
        assertFalse(RuntimeModule.isTrustedSigner(Set.of(HOST), Set.of(), Set.of(UPSTREAM)));
    }

    @Test
    public void acceptsTrustedUpstreamSignerEvenIfExpectedIsEmpty() {
        assertTrue(RuntimeModule.isTrustedSigner(Set.of(), Set.of(UPSTREAM), Set.of(UPSTREAM)));
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;
public final class TxGate {
    private TxGate() {}
    public static boolean allowed(boolean negotiated, boolean codecReady, boolean userArmed, boolean receiving) {
        return negotiated && codecReady && userArmed && !receiving;
    }
}

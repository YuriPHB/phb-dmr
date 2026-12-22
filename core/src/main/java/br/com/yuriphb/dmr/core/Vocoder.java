// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;
/** Boundary for a separately authorized AMBE+2 implementation. No codec bundled. */
public interface Vocoder extends AutoCloseable {
    boolean ready();
    byte[] encode(short[] pcm160) throws Exception;
    short[] decode(byte[] ambe9) throws Exception;
    @Override void close();
}

// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;
import java.util.Locale;
public final class Profile {
    public final String callsign, host; public final int id, port, talkgroup;
    public Profile(String callsign, int id, String host, int port, int talkgroup) {
        this.callsign = callsign.trim().toUpperCase(Locale.ROOT); this.host = host.trim();
        if (!this.callsign.matches("[A-Z0-9]{3,8}")) throw new IllegalArgumentException("Indicativo inválido");
        if (id < 1 || id > 16777215) throw new IllegalArgumentException("ID DMR inválido");
        if (!this.host.matches("[A-Za-z0-9.:-]{1,253}")) throw new IllegalArgumentException("Servidor inválido");
        if (port < 1 || port > 65535 || talkgroup < 1 || talkgroup > 16777215) throw new IllegalArgumentException("Porta ou TG inválido");
        this.id=id; this.port=port; this.talkgroup=talkgroup;
    }
}

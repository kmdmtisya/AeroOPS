package com.aeroops.stands;

import java.util.UUID;

public record StandView(UUID id, String code, String terminal) {

    public static StandView from(Stand stand) {
        return new StandView(stand.getId(), stand.getCode(), stand.getTerminal());
    }
}

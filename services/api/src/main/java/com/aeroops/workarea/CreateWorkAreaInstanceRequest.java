package com.aeroops.workarea;

public record CreateWorkAreaInstanceRequest(
        String sourceCode,
        String scope,
        String terminal,
        String organization,
        String serviceMode
) {
}

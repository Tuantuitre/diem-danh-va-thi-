package com.qrattend.attempt;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.security.Principal;

@Getter
@AllArgsConstructor
public class AttemptPrincipal implements Principal {

    private final Long attemptId;
    private final Long examId;
    private final String studentCode;
    private final String fullName;

    @Override
    public String getName() {
        return "attempt:" + attemptId;
    }
}

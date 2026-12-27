package br.com.locci.adscreen.organization.address;

import org.springframework.security.access.AccessDeniedException;

/** A pessoa abriu o endereço de uma organização em que ela não está. */
public class NotMemberException extends AccessDeniedException {

    public NotMemberException() {
        super("Esta conta não é desta organização.");
    }
}

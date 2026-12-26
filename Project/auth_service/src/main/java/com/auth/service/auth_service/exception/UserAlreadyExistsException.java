package com.auth.service.auth_service.exception;

/***
 * We didn't build this class with any lambok annotation because that extension do not work with inherited superclass fields like throwable message
 Lombok only inspects fields declared in this class: UserAlreadyExistsException has zero fields of its own—the detailMessage field lives inside Throwable (grandparent of RuntimeException).

 Lombok has @StandardException (in lombok.experimental), which automatically generates the 4 standard constructors:

 ()
 (String message)
 (Throwable cause)
 (String message, Throwable cause)

but these 3 line constructor is fail safe and not experimental so it is preferred
 */
public class UserAlreadyExistsException extends RuntimeException{
    public UserAlreadyExistsException(String message){
        super(message);
    }
}

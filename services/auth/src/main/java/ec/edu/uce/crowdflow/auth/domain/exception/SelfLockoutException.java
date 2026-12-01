package ec.edu.uce.crowdflow.auth.domain.exception;

/** A Super Admin tried to disable their own account or drop their own SUPER_ADMIN role. */
public class SelfLockoutException extends RuntimeException {

    public SelfLockoutException() {
        super("You cannot disable your own account or remove your own SUPER_ADMIN role");
    }
}

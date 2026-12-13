package com.marinatower.modules.user;

import java.util.List;

/** Fixed values for users. */
public class UserConstants {

    private UserConstants() {
    }

    /** Does automatic actions: work orders created from alarms, "alarm cleared" notes. */
    public static final long SYSTEM_USER_ID = 1;

    /** Request header that says which user is acting, e.g. X-User-Id: 4 */
    public static final String USER_ID_HEADER = "X-User-Id";

    public static class Role {
        public static final String SYSTEM = "SYSTEM";
        public static final String ADMIN = "ADMIN";
        public static final String TECHNICIAN = "TECHNICIAN";

        /** Roles that can be given through the API (SYSTEM is only the built-in System user). */
        public static final List<String> ASSIGNABLE = List.of(ADMIN, TECHNICIAN);
    }
}

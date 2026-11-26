package utils;

import jakarta.servlet.http.HttpSession;

public class SessionAttribute<T> {
    private final Class<T> clazz;
    private final String name;

    public SessionAttribute(Class<T> clazz, String name) {
        this.clazz = clazz;
        this.name = name;
    }

    public T get(HttpSession session) {
        return clazz.cast(session.getAttribute(name));
    }
}

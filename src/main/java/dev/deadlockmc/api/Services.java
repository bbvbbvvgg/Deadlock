package dev.deadlockmc.api;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
public final class Services {
    private static final ConcurrentHashMap<Class<?>,Object> SERVICES=new ConcurrentHashMap<>();
    private Services(){}
    public static <T> void register(Class<T> type,T service) { SERVICES.put(type,type.cast(service)); }
    public static <T> Optional<T> find(Class<T> type) { return Optional.ofNullable(SERVICES.get(type)).map(type::cast); }
}

package com.ysy.jwtauth.user;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

/**
 * 메모리에 사용자를 보관하는 저장소. 서버를 다시 켜면 비워진다.
 */
@Repository
public class UserStore {

    private final Map<String, User> users = new ConcurrentHashMap<>();

    public Optional<User> findByUsername(String username) {
        return Optional.ofNullable(users.get(username));
    }

    /**
     * 같은 이름이 없을 때만 저장한다. 동시에 같은 이름으로 가입해도 하나만 저장된다.
     *
     * @return 저장했으면 true, 이미 있으면 false
     */
    public boolean saveIfAbsent(User user) {
        return users.putIfAbsent(user.username(), user) == null;
    }
}

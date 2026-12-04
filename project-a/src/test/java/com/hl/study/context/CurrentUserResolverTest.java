package com.hl.study.context;

import com.hl.study.common.BusinessException;
import com.hl.study.user.entity.User;
import com.hl.study.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 覆盖 D-52：@CurrentUser 默认注入 userId，不再为拿 id 查 user 表。
 */
class CurrentUserResolverTest {

    private UserService userService;
    private CurrentUserResolver resolver;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        resolver = new CurrentUserResolver();
        // 字段注入，测试里直接反射赋值，避免为一个纯逻辑类起 Spring 容器
        org.springframework.test.util.ReflectionTestUtils.setField(resolver, "userService", userService);
        UserContext.set(7L);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @SuppressWarnings("unused")
    private void takeUserId(@CurrentUser Long userId) {
    }

    @SuppressWarnings("unused")
    private void takeUser(@CurrentUser User user) {
    }

    private MethodParameter param(String name, Class<?> type) throws NoSuchMethodException {
        return new MethodParameter(CurrentUserResolverTest.class.getDeclaredMethod(name, type), 0);
    }

    @Test
    @DisplayName("Long 参数只回填 userId，不查 user 表")
    void injectsUserIdWithoutQuery() throws Exception {
        Object value = resolver.resolveArgument(param("takeUserId", Long.class), null, null, null);

        assertThat(value).isEqualTo(7L);
        verifyNoInteractions(userService);
    }

    @Test
    @DisplayName("声明 User 参数时才回表查询")
    void injectsUserEntityWhenDeclared() throws Exception {
        User u = new User();
        u.setId(7L);
        when(userService.getById(7L)).thenReturn(u);

        Object value = resolver.resolveArgument(param("takeUser", User.class), null, null, null);

        assertThat(value).isSameAs(u);
        verify(userService).getById(7L);
    }

    @Test
    @DisplayName("未登录（ThreadLocal 为空）抛 UNAUTHORIZED，不落到下游")
    void rejectsAnonymous() throws Exception {
        UserContext.clear();

        assertThatThrownBy(() -> resolver.resolveArgument(param("takeUserId", Long.class), null, null, null))
                .isInstanceOf(BusinessException.class);

        verifyNoInteractions(userService);
    }
}

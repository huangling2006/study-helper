package com.hl.study.context;

import com.hl.study.common.BusinessException;
import com.hl.study.common.ErrorCode;
import com.hl.study.user.entity.User;
import com.hl.study.user.service.UserService;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import jakarta.annotation.Resource;

/**
 * 把登录态注入到 Controller 参数。
 * <p>默认只注入 userId（{@code @CurrentUser Long userId}）——受保护接口不再为拿一个 id 去查 user 表；
 * 只有参数类型声明为 {@code User} 时才回表查询，供确实需要用户对象的场景使用。
 */
@Component
public class CurrentUserResolver implements HandlerMethodArgumentResolver {

    @Resource
    private UserService userService;

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Long userId = UserContext.get();
        if (userId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Class<?> type = parameter.getParameterType();
        if (Long.class.equals(type) || long.class.equals(type)) {
            return userId;
        }
        return userService.getById(userId);
    }
}
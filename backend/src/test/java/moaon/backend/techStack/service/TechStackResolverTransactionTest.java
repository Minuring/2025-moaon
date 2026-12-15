package moaon.backend.techStack.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import moaon.backend.fixture.ServiceLayerTest;
import moaon.backend.techStack.TechStackAliasRepository;
import moaon.backend.techStack.TechStackRegistrar;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@ServiceLayerTest
class TechStackResolverTransactionTest {

    @Autowired
    private TechStackRepository techStackRepository;

    @Autowired
    private TechStackAliasRepository techStackAliasRepository;

    @Autowired
    private TechStackRegistrar techStackRegistrar;

    @Autowired
    private TechStackRegistrationRepository techStackRegistrationRepository;

    @DisplayName("resolveOrRegister: 기술 목록을 읽은 뒤 다른 분석이 등록한 hibernate를 다시 등록하다 유니크 제약을 위반하면 등록된 hibernate를 쓰고 등록 이력은 남기지 않는다.")
    @Test
    void resolveOrRegister_usesConcurrentlyRegisteredOnUniqueViolation() {
        // given
        TechStack hibernate = techStackRepository.save(new TechStack("hibernate"));
        TechStackResolver resolver = new TechStackResolver(snapshotBefore(hibernate), techStackAliasRepository, techStackRegistrar);
        long registrationCount = techStackRegistrationRepository.count();

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Hibernate"), 10L, "https://blog.test/1");

        // then
        assertThat(result).containsExactly(hibernate);
        assertThat(techStackRegistrationRepository.count()).isEqualTo(registrationCount);
    }

    private TechStackRepository snapshotBefore(TechStack registeredLater) {
        return (TechStackRepository) Proxy.newProxyInstance(
                TechStackRepository.class.getClassLoader(), new Class<?>[]{TechStackRepository.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("findAll") && method.getParameterCount() == 0) {
                        return techStackRepository.findAll().stream()
                                .filter(techStack -> !techStack.equals(registeredLater))
                                .toList();
                    }
                    try {
                        return method.invoke(techStackRepository, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}

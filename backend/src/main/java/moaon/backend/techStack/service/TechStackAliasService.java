package moaon.backend.techStack.service;

import lombok.RequiredArgsConstructor;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.techStack.TechStackAliasRepository;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackAlias;
import moaon.backend.techStack.domain.TechStackMatchKeys;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechStackAliasService {

    private final TechStackRepository techStackRepository;
    private final TechStackAliasRepository techStackAliasRepository;
    private final TechStackRegistrationRepository techStackRegistrationRepository;

    @Transactional
    public void create(String aliasName, String targetName) {
        if (!techStackRegistrationRepository.existsByTechStackName(aliasName)) {
            throw new CustomException(ErrorCode.TECHSTACK_ALIAS_NOT_REGISTERED);
        }
        TechStackMatchKeys matchKeys = new TechStackMatchKeys(techStackAliasRepository.findAll());
        String aliasKey = TechStack.matchKey(aliasName);
        String targetKey = matchKeys.of(targetName);
        if (!existsTechStack(matchKeys, targetKey)) {
            throw new CustomException(ErrorCode.TECHSTACK_NOT_FOUND);
        }
        if (aliasKey.equals(targetKey)) {
            throw new CustomException(ErrorCode.TECHSTACK_ALIAS_SELF);
        }
        if (matchKeys.isAlias(aliasName) || matchKeys.isAliasTarget(aliasName)) {
            throw new CustomException(ErrorCode.TECHSTACK_ALIAS_DUPLICATED);
        }
        try {
            techStackAliasRepository.save(new TechStackAlias(aliasKey, targetKey));
        } catch (DataIntegrityViolationException e) {
            throw new CustomException(ErrorCode.TECHSTACK_ALIAS_DUPLICATED, e);
        }
    }

    private boolean existsTechStack(TechStackMatchKeys matchKeys, String matchKey) {
        return techStackRepository.findAll().stream()
                .anyMatch(techStack -> matchKeys.of(techStack.getName()).equals(matchKey));
    }
}

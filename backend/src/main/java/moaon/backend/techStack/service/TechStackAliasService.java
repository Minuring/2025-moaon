package moaon.backend.techStack.service;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.search.ElasticSearchService;
import moaon.backend.techStack.ArticleTechStackRepository;
import moaon.backend.techStack.ProjectTechStackRepository;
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
    private final ArticleTechStackRepository articleTechStackRepository;
    private final ProjectTechStackRepository projectTechStackRepository;
    private final ElasticSearchService elasticSearchService;

    @Transactional
    public void create(String aliasName, String targetName) {
        if (!techStackRegistrationRepository.existsByTechStackName(aliasName)) {
            throw new CustomException(ErrorCode.TECHSTACK_ALIAS_NOT_REGISTERED);
        }
        TechStackMatchKeys matchKeys = new TechStackMatchKeys(techStackAliasRepository.findAll());
        String aliasKey = TechStack.matchKey(aliasName);
        String targetKey = matchKeys.of(targetName);
        TechStack target = findByMatchKey(matchKeys, targetKey)
                .orElseThrow(() -> new CustomException(ErrorCode.TECHSTACK_NOT_FOUND));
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
        techStackRepository.findByName(aliasName)
                .ifPresent(alias -> mergeInto(alias, target));
        techStackRegistrationRepository.findAllByTechStackName(aliasName)
                .forEach(registration -> registration.mergeInto(target.getName()));
    }

    /**
     * alias에 연결된 글과 프로젝트를 target으로 옮기고 alias를 지운다. 기술이 바뀐 글은 검색 색인을 다시 요청한다.
     */
    private void mergeInto(TechStack alias, TechStack target) {
        List<Long> movedArticleIds = articleTechStackRepository.findArticleIds(alias);
        articleTechStackRepository.replace(alias, target);
        projectTechStackRepository.replace(alias, target);
        techStackRepository.delete(alias);
        movedArticleIds.forEach(elasticSearchService::requestIndex);
    }

    private Optional<TechStack> findByMatchKey(TechStackMatchKeys matchKeys, String matchKey) {
        return techStackRepository.findAll().stream()
                .filter(techStack -> matchKeys.of(techStack.getName()).equals(matchKey))
                .findFirst();
    }
}

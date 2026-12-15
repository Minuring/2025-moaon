package moaon.backend.techStack.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.dto.TechStackAliasRequest;
import moaon.backend.techStack.service.TechStackAliasService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/tech-stacks/aliases")
@RequiredArgsConstructor
public class TechStackAliasApiController {

    private final TechStackAliasService techStackAliasService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void create(@RequestBody @Valid TechStackAliasRequest request) {
        techStackAliasService.create(request.aliasName(), request.targetName());
    }
}

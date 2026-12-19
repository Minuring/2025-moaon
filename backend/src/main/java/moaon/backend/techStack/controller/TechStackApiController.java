package moaon.backend.techStack.controller;

import java.util.List;
import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.dto.TechStackResponse;
import moaon.backend.techStack.service.TechStackService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/tech-stacks")
@RequiredArgsConstructor
public class TechStackApiController {

    private final TechStackService techStackService;

    @GetMapping
    public List<TechStackResponse> search(@RequestParam String name) {
        return techStackService.searchByName(name);
    }
}

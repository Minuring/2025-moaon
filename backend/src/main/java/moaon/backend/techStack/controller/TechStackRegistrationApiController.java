package moaon.backend.techStack.controller;

import java.util.List;
import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.dto.TechStackRegistrationResponse;
import moaon.backend.techStack.service.TechStackRegistrationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/tech-stacks/registrations")
@RequiredArgsConstructor
public class TechStackRegistrationApiController {

    private final TechStackRegistrationService techStackRegistrationService;

    @GetMapping
    public List<TechStackRegistrationResponse> list() {
        return techStackRegistrationService.findAll();
    }

    @PostMapping("/{id}/keep")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void keep(@PathVariable Long id) {
        techStackRegistrationService.keep(id);
    }
}

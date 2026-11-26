package ai.hams.api.Controller;

import ai.hams.api.Controller.dto.RescoreResponse;
import ai.hams.api.service.RescoreService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP endpoint for tenant actions. */
@RestController
public class TenantController {

    private final RescoreService rescore;

    /** Creates the controller with the re-score service. */
    public TenantController(RescoreService rescore) {
        this.rescore = rescore;
    }

    /** POST /tenants/{tenantId}/rescore: re-scores the tenant's calls from the last 30 days. */
    @PostMapping("/tenants/{tenantId}/rescore")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RescoreResponse rescore(@PathVariable long tenantId) {
        return rescore.rescore(tenantId);
    }
}

package com.fitness.plan.web;

import com.fitness.plan.internal.service.PlanService;
import com.fitness.plan.web.dto.PlanResponses;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 2 of docs/09 §9.4, the right-hand side: the programme the client is on.
 *
 * <p>Read-only here. A trainer <em>may</em> edit their client's programme — that is docs/05 §5.2 and
 * it already works through the ordinary plan endpoints — but the client card only needs to show it,
 * with a way through to the builder.
 *
 * <p>The route carries a {@code clientId}, so the guard {@code coaching} registers has already run.
 * {@link PlanService#tree} then applies the plan module's own rule on top, which is what keeps this
 * correct even if the route were ever reached another way.
 */
@RestController
@RequestMapping("/api/{version}/clients/{clientId}")
@RequiredArgsConstructor
public class ClientPlanController {

    private final PlanService plans;

    @GetMapping(path = "/plan", version = "1")
    public PlanResponses.PlanTreeResponse activePlan(@PathVariable UUID clientId) {
        return PlanWebMapper.toTree(plans.activePlanOf(clientId));
    }
}

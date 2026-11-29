package com.stockpurchaseorder.backend.reporting;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reporting")
public class ReportingController {
    private final ReportingService reporting;
    public ReportingController(ReportingService reporting){this.reporting=reporting;}

    @GetMapping("/dashboard")
    public ReportingService.Dashboard dashboard(Authentication actor){
        return reporting.dashboard(actor!=null && actor.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")));
    }
    @GetMapping("/procurement")
    public ReportingService.Procurement procurement(
        @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){
        return reporting.procurement(from,to);
    }
}

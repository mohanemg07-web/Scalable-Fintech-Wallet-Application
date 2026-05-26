package com.wallet.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wallet.dto.NlpSearchResponse;
import com.wallet.dto.TransactionDto;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.model.TransactionStatus;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.TransactionRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class TransactionSearchService {

    private static final Logger log = LoggerFactory.getLogger(TransactionSearchService.class);
    private static final String SYSTEM_PROMPT =
            "You are a SQL filter extractor. Given a natural language transaction search query, " +
            "return ONLY a JSON object with these optional fields: " +
            "{ description_contains: string, min_amount: number, max_amount: number, days_back: number, status: string }. " +
            "Return only valid JSON, no explanation.";

    private final OpenAiClient openAi;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    public TransactionSearchService(OpenAiClient openAi,
                                    TransactionRepository transactionRepository,
                                    AccountRepository accountRepository) {
        this.openAi = openAi;
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    public NlpSearchResponse search(UUID userId, String query, int page, int size) {
        Account account = accountRepository.findByUserId(userId).orElse(null);
        if (account == null) {
            return new NlpSearchResponse(empty(), Page.empty(), false);
        }
        UUID accountId = account.getId();

        ParsedFilters parsed = parseWithAi(query);
        boolean aiFallback = parsed == null;
        if (aiFallback) {
            parsed = new ParsedFilters(query, null, null, null, null);
        }

        Specification<Transaction> spec = buildSpec(accountId, parsed);
        Page<Transaction> result = transactionRepository.findAll(
                spec,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        List<String> chips = buildChips(parsed);
        NlpSearchResponse.ParsedFilters dtoFilters = new NlpSearchResponse.ParsedFilters(
                parsed.descriptionContains, parsed.minAmount, parsed.maxAmount,
                parsed.daysBack, parsed.status, chips);
        return new NlpSearchResponse(dtoFilters, result.map(TransactionDto::from), aiFallback);
    }

    private ParsedFilters parseWithAi(String query) {
        if (!openAi.isEnabled()) return null;
        try {
            String json = openAi.chat(SYSTEM_PROMPT, query, true);
            if (json == null || json.isBlank()) return null;
            JsonNode node = mapper.readTree(json);
            String descContains = optString(node, "description_contains");
            Double minAmount = optDouble(node, "min_amount");
            Double maxAmount = optDouble(node, "max_amount");
            Integer daysBack = optInt(node, "days_back");
            String status = optString(node, "status");
            return new ParsedFilters(descContains, minAmount, maxAmount, daysBack, status);
        } catch (Exception e) {
            log.warn("NLP parse failed: {}", e.getMessage());
            return null;
        }
    }

    private Specification<Transaction> buildSpec(UUID accountId, ParsedFilters f) {
        return (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.or(
                    cb.equal(root.get("senderId"), accountId),
                    cb.equal(root.get("receiverId"), accountId)
            ));
            if (f.descriptionContains != null && !f.descriptionContains.isBlank()) {
                ps.add(cb.like(cb.lower(root.get("description")),
                        "%" + f.descriptionContains.toLowerCase() + "%"));
            }
            if (f.minAmount != null) {
                ps.add(cb.greaterThanOrEqualTo(root.get("amount"), BigDecimal.valueOf(f.minAmount)));
            }
            if (f.maxAmount != null) {
                ps.add(cb.lessThanOrEqualTo(root.get("amount"), BigDecimal.valueOf(f.maxAmount)));
            }
            if (f.daysBack != null && f.daysBack > 0) {
                ps.add(cb.greaterThanOrEqualTo(root.get("createdAt"),
                        OffsetDateTime.now().minusDays(f.daysBack)));
            }
            if (f.status != null && !f.status.isBlank()) {
                try {
                    ps.add(cb.equal(root.get("status"),
                            TransactionStatus.valueOf(f.status.toUpperCase())));
                } catch (IllegalArgumentException ignored) {}
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    private List<String> buildChips(ParsedFilters f) {
        List<String> chips = new ArrayList<>();
        if (f.descriptionContains != null && !f.descriptionContains.isBlank()) chips.add("description ~ \"" + f.descriptionContains + "\"");
        if (f.minAmount != null) chips.add("amount ≥ $" + f.minAmount);
        if (f.maxAmount != null) chips.add("amount ≤ $" + f.maxAmount);
        if (f.daysBack != null) chips.add("last " + f.daysBack + " day" + (f.daysBack == 1 ? "" : "s"));
        if (f.status != null) chips.add("status = " + f.status.toUpperCase());
        return chips;
    }

    private NlpSearchResponse.ParsedFilters empty() {
        return new NlpSearchResponse.ParsedFilters(null, null, null, null, null, List.of());
    }

    private String optString(JsonNode n, String field) {
        return Optional.ofNullable(n.get(field)).filter(v -> !v.isNull()).map(JsonNode::asText).orElse(null);
    }

    private Double optDouble(JsonNode n, String field) {
        return Optional.ofNullable(n.get(field)).filter(v -> v.isNumber()).map(JsonNode::asDouble).orElse(null);
    }

    private Integer optInt(JsonNode n, String field) {
        return Optional.ofNullable(n.get(field)).filter(v -> v.isNumber()).map(JsonNode::asInt).orElse(null);
    }

    private record ParsedFilters(String descriptionContains, Double minAmount, Double maxAmount,
                                 Integer daysBack, String status) {}
}

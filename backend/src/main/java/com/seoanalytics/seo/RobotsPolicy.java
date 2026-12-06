package com.seoanalytics.seo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parser and evaluator for {@code robots.txt} rules.
 *
 * <p>Evaluation follows the usual longest-match rule: the most specific matching
 * {@code Allow}/{@code Disallow} path wins, and an allow rule wins a tie. A crawler-specific
 * group takes precedence over the {@code *} group. The parser is intentionally small but
 * shared by the audit, AI visibility, and competitor workflows so they all interpret the
 * same file the same way.</p>
 */
public final class RobotsPolicy {

    private static final String WILDCARD = "*";

    private final List<Group> groups;

    private RobotsPolicy(List<Group> groups) {
        this.groups = List.copyOf(groups);
    }

    public static RobotsPolicy parse(String body) {
        List<Group> parsed = new ArrayList<>();
        List<String> agents = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
        boolean hasRules = false;

        String text = body == null ? "" : body;
        for (String rawLine : text.split("\\R")) {
            String line = rawLine.replaceAll("#.*$", "").trim();
            if (line.isBlank() || !line.contains(":")) {
                continue;
            }
            int separator = line.indexOf(':');
            String key = line.substring(0, separator).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(separator + 1).trim();

            if ("user-agent".equals(key)) {
                if (hasRules && !agents.isEmpty()) {
                    parsed.add(new Group(List.copyOf(agents), List.copyOf(rules)));
                    agents = new ArrayList<>();
                    rules = new ArrayList<>();
                    hasRules = false;
                }
                if (!value.isBlank()) {
                    agents.add(value.toLowerCase(Locale.ROOT));
                }
            } else if (("allow".equals(key) || "disallow".equals(key)) && !agents.isEmpty()) {
                hasRules = true;
                // An empty Disallow means "allow everything" and carries no useful rule.
                if (!value.isBlank()) {
                    rules.add(new Rule("allow".equals(key), value));
                }
            }
        }
        if (!agents.isEmpty()) {
            parsed.add(new Group(List.copyOf(agents), List.copyOf(rules)));
        }
        return new RobotsPolicy(parsed);
    }

    public Decision evaluate(String userAgent, String path) {
        String agent = normalizeAgent(userAgent);
        String target = normalizePath(path);

        List<Group> specific = groups.stream()
                .filter(group -> group.agents().stream().anyMatch(candidate -> candidate.equals(agent)))
                .toList();
        boolean explicit = !specific.isEmpty();
        List<Group> selected = explicit
                ? specific
                : groups.stream().filter(group -> group.agents().contains(WILDCARD)).toList();

        if (selected.isEmpty()) {
            return new Decision(true, false, null, null);
        }

        Rule bestAllow = null;
        Rule bestDisallow = null;
        for (Group group : selected) {
            for (Rule rule : group.rules()) {
                if (!matches(rule.path(), target)) {
                    continue;
                }
                if (rule.allow()) {
                    if (bestAllow == null || rule.path().length() > bestAllow.path().length()) {
                        bestAllow = rule;
                    }
                } else if (bestDisallow == null || rule.path().length() > bestDisallow.path().length()) {
                    bestDisallow = rule;
                }
            }
        }

        if (bestAllow == null && bestDisallow == null) {
            return new Decision(true, explicit, null, explicit ? agent : WILDCARD);
        }
        if (bestAllow != null && (bestDisallow == null
                || bestAllow.path().length() >= bestDisallow.path().length())) {
            return new Decision(true, explicit, bestAllow.path(), explicit ? agent : WILDCARD);
        }
        return new Decision(false, explicit, bestDisallow.path(), explicit ? agent : WILDCARD);
    }

    private static String normalizeAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return WILDCARD;
        }
        String normalized = userAgent.trim().toLowerCase(Locale.ROOT);
        int slash = normalized.indexOf('/');
        if (slash >= 0) {
            normalized = normalized.substring(0, slash);
        }
        return normalized.isBlank() ? WILDCARD : normalized;
    }

    private static String normalizePath(String path) {
        if (path == null || path.isBlank()) {
            return "/";
        }
        return path.startsWith("/") ? path : "/" + path;
    }

    private static boolean matches(String expression, String path) {
        String rule = expression;
        boolean endAnchored = rule.endsWith("$");
        if (endAnchored) {
            rule = rule.substring(0, rule.length() - 1);
        }
        String regex = Pattern.quote(rule).replace("*", "\\E.*\\Q");
        regex = "^" + regex + (endAnchored ? "$" : ".*");
        return path.matches(regex);
    }

    /** Outcome for one crawler and one URL path. */
    public record Decision(boolean allowed, boolean explicit, String rule, String matchedAgent) {
    }

    private record Rule(boolean allow, String path) {
    }

    private record Group(List<String> agents, List<Rule> rules) {
    }
}

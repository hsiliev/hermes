package bg.hermes.controller;

import java.util.List;

/** What the dashboard says about a check that could not be read: how long, what to do, and the technical details. */
public record Trouble(String headline, String advice, List<String> details) {
}

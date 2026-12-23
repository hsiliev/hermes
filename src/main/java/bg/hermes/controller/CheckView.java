package bg.hermes.controller;

/**
 * One row of a car on the dashboard. {@code date} and {@code detail} are empty when there is nothing to show;
 * {@code trouble} is null unless the check could not be read; {@code group} names the place ("София") the check belongs to, or is null.
 */
public record CheckView(String title, String url, Tone tone, String state, String date, String detail, Trouble trouble, String group) {

    public CheckView(String title, String url, Tone tone, String state, String date, String detail) {
        this(title, url, tone, state, date, detail, null, null);
    }
}

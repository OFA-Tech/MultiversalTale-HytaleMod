package net.ofatech.multiversaltale.domain.model.sky;

/** One season of a calendar another mod wrote: its name and how many days it lasts. */
public record CalendarSeason(String name, int days) {

    public CalendarSeason {
        Check.that(!name.isBlank(), "name needs a text");
        Check.that(days > 0, "days must be above zero");
    }
}

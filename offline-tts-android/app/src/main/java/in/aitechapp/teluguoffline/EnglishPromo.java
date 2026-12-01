package in.aitechapp.teluguoffline;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import static in.aitechapp.teluguoffline.NarrationDirector.Emotion.*;
import in.aitechapp.teluguoffline.NarrationDirector.Segment;

/** English commercial delivery, using the speaker's native timing and complete clauses. */
final class EnglishPromo {
  private static final Pattern CTA = Pattern.compile("^(?:download|try|get started|sign up|subscribe|shop|discover|visit|order|tap|open|join|book|start|make your|create your)\\b.*");
  private static final Pattern REVEAL = Pattern.compile("^(?:meet|introducing|now available|say hello to)\\b.*");
  private static final Pattern BENEFIT = Pattern.compile("^(?:now you can|so you can|turn your|all you need|all i have|that.s enough|built for|made for)\\b.*");
  private static final float HOOK_RATE = 1.04f;
  private static final int HOOK_BEAT = 105;

  static List<Segment> plan(String script, boolean promo) {
    List<Segment> base = NarrationDirector.planExact(script, NarrationDirector.Style.AUTO);
    List<Segment> directed = new ArrayList<>(base.size());
    for (int i = 0; i < base.size(); i++) {
      Segment s = base.get(i);
      String t = s.text.trim().toLowerCase(Locale.ROOT);
      Segment next;
      if (!promo) next = line(s, NEUTRAL, 1, 220);
      else if (s.emotion == SERIOUS || s.emotion == EMPATHY || s.emotion == PLAYFUL || s.emotion == WRY) next = s;
      else if (t.endsWith("?")) next = line(s, QUESTION, 1.02f, 235);
      else if (CTA.matcher(t).matches()) next = line(s, CALL_TO_ACTION, 1.045f, 190);
      else if (REVEAL.matcher(t).matches()) next = line(s, WELCOME, 1.01f, 215);
      else if (BENEFIT.matcher(t).matches()) next = line(s, MOTIVATING, 1.025f, 150);
      else if (s.emotion != NEUTRAL) next = s;
      else if (i == 0 || (i == 1 && pairedOpening(base.get(0).text, s.text)))
        next = line(s, HOOK, HOOK_RATE, HOOK_BEAT);
      else next = line(s, NEUTRAL, 1.035f, 165);
      directed.add(next);
    }
    return directed;
  }

  private static Segment line(Segment s, NarrationDirector.Emotion emotion, float rate, int pause) {
    return new Segment(s.text, emotion, rate, 1f, pause);
  }

  private static boolean pairedOpening(String a, String b) {
    String[] first = a.trim().toLowerCase(Locale.ROOT).split("\\s+");
    String[] second = b.trim().toLowerCase(Locale.ROOT).split("\\s+");
    return first.length >= 2 && first.length <= 4 && second.length >= 2 && second.length <= 4
        && first[0].equals(second[0]);
  }

  private static boolean defaultOpening(Segment s) {
    return s.emotion == HOOK && s.rate == HOOK_RATE && s.pitch == 1f && s.pauseAfterMs == HOOK_BEAT;
  }

  static List<Segment> phrases(List<Segment> plan, boolean promo) {
    if (!promo || plan.size() < 2) return plan;
    Segment a = plan.get(0), b = plan.get(1);
    if (!defaultOpening(a) || !defaultOpening(b) || !pairedOpening(a.text, b.text)) return plan;
    // Give the neural model both beats of a parallel hook in one utterance.
    // An editor override to either line retains its independent timing.
    List<Segment> result = new ArrayList<>(plan.size() - 1);
    result.add(new Segment(a.text + " " + b.text, HOOK, b.rate, b.pitch, b.pauseAfterMs));
    result.addAll(plan.subList(2, plan.size()));
    return result;
  }

  private EnglishPromo() {}
}

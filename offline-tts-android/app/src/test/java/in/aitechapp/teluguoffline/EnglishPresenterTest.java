package in.aitechapp.teluguoffline;

import org.junit.Test;
import static org.junit.Assert.*;

public class EnglishPresenterTest {
  @Test public void bothPresentersUseTheOriginalPackAndDifferentBankRows() {
    var male = java.util.Arrays.stream(ModelCatalog.VOICES).filter(v -> v.id.equals("supertonic3-en-m1")).findFirst().get();
    var female = java.util.Arrays.stream(ModelCatalog.VOICES).filter(v -> v.id.equals("supertonic3-en-f1")).findFirst().get();
    var parent = new java.io.File("models");
    var oldDirectory = new java.io.File(parent, male.id + "-cca5a0e6c96e");
    assertEquals(5, male.englishPreset().bankIndex);
    assertEquals(0, female.englishPreset().bankIndex);
    assertEquals(oldDirectory, new AlternativePack(parent, male).root);
    assertEquals(oldDirectory, new AlternativePack(parent, female).root);
  }

  @Test public void promoPlansTheReadAndPreservesManualPauses() {
    String ad = "No laptop. No PC. Meet Voice Studio. Turn your idea into a story. Ready to record? Try it today.";
    var plan = EnglishPromo.plan(ad, true);
    DirectionContract.validate(ad, plan);
    assertEquals(NarrationDirector.Emotion.WELCOME, plan.get(2).emotion);
    assertEquals(NarrationDirector.Emotion.MOTIVATING, plan.get(3).emotion);
    assertEquals(NarrationDirector.Emotion.QUESTION, plan.get(4).emotion);
    assertEquals(NarrationDirector.Emotion.CALL_TO_ACTION, plan.get(5).emotion);
    assertEquals("Try it today!", SupertonicVoice.directedText(plan.get(5), true));
    assertEquals("Try it today.", SupertonicVoice.directedText(plan.get(5), false));
    assertTrue(plan.get(0).rate > 1);
    assertEquals("No laptop. No PC.", EnglishPromo.phrases(plan, true).get(0).text);
    assertEquals(6, EnglishPromo.phrases(EnglishPromo.plan(ad, false), false).size());
    var first = plan.get(0);
    plan.set(0, new NarrationDirector.Segment(first.text, first.emotion, first.rate, first.pitch, 400));
    assertEquals(6, EnglishPromo.phrases(plan, true).size());
  }

  @Test public void acronymPronunciationPreservesOtherWords() {
    assertEquals("Just nineteen dollars and ninety-nine cents.", SupertonicVoice.spokenText("Just $19.99."));
    assertEquals("one cent and one dollar", SupertonicVoice.spokenText("$0.01 and $1"));
    assertEquals("USB2 stays, you ess bee and four kay.", SupertonicVoice.spokenText("USB2 stays, USB and 4K."));
    assertEquals("No pee see. A piece of popcorn. MPC and PCI.", SupertonicVoice.spokenText("No PC. A piece of popcorn. MPC and PCI."));
  }

  @Test public void comedyDirectionPreservesWordsAndRespectsNeutralDelivery() {
    var line = NarrationDirector.planExact("Just kidding!", NarrationDirector.Style.AUTO).get(0);
    assertEquals(NarrationDirector.Emotion.PLAYFUL, line.emotion);
    assertEquals("Just kidding! <laugh>", SupertonicVoice.directedText(line, true));
    assertEquals("Just kidding!", SupertonicVoice.directedText(line, false));
  }

  @Test public void explicitCuesArePreservedAndASeriousLineStaysSerious() {
    var sad = NarrationDirector.planExact("Sorry to hear that <sigh>.", NarrationDirector.Style.AUTO).get(0);
    assertEquals(sad.text, SupertonicVoice.directedText(sad, true));
    var warning = NarrationDirector.planExact("On a serious note, be careful.", NarrationDirector.Style.AUTO).get(0);
    assertEquals(NarrationDirector.Emotion.SERIOUS, warning.emotion);
    assertEquals(warning.text, SupertonicVoice.directedText(warning, true));
  }
}

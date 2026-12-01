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

  @Test public void acronymPronunciationPreservesOtherWords() {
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

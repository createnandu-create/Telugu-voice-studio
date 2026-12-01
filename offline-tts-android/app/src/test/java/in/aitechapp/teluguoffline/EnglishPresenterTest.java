package in.aitechapp.teluguoffline;

import org.junit.Test;
import static org.junit.Assert.*;

public class EnglishPresenterTest {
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

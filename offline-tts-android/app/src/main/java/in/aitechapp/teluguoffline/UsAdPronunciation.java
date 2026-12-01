package in.aitechapp.teluguoffline;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Speech-only US dollar prices and product initialisms for the English narrators. */
final class UsAdPronunciation {
  private static final Pattern TERM = Pattern.compile("(?<![\\p{L}\\p{N}])(?:PC|USA|USB|HD|4K)(?![\\p{L}\\p{N}])");
  private static final Pattern PRICE = Pattern.compile("(?<![\\p{L}\\p{N}$])\\$(\\d{1,3}(?:,\\d{3})+|\\d{1,9})(?:\\.(\\d{2}))?(?![\\p{L}\\p{N}]|[.,]\\d)");
  private static final String[] SMALL = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
  private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};

  private static String number(int n) {
    if (n < 20) return SMALL[n];
    int scale = n >= 1000000 ? 1000000 : n >= 1000 ? 1000 : n >= 100 ? 100 : 10;
    String head = scale == 10 ? TENS[n/10] : number(n/scale) +
        (scale == 100 ? " hundred" : scale == 1000 ? " thousand" : " million");
    return n % scale == 0 ? head : head + (scale == 10 ? "-" : " ") + number(n % scale);
  }

  static String apply(String text) {
    Matcher terms = TERM.matcher(text.trim());
    StringBuffer words = new StringBuffer();
    while (terms.find()) {
      String spoken;
      switch (terms.group()) {
        case "PC": spoken = "pee see"; break;
        case "USA": spoken = "you ess ay"; break;
        case "USB": spoken = "you ess bee"; break;
        case "HD": spoken = "aitch dee"; break;
        default: spoken = "four kay";
      }
      terms.appendReplacement(words, spoken);
    }
    Matcher prices = PRICE.matcher(terms.appendTail(words));
    StringBuffer result = new StringBuffer();
    while (prices.find()) {
      String digits = prices.group(1).replace(",", "");
      if (digits.length() > 9) continue;
      int dollars = Integer.parseInt(digits);
      int cents = prices.group(2) == null ? 0 : Integer.parseInt(prices.group(2));
      String amount = dollars == 0 && cents > 0 ? "" : number(dollars) + (dollars == 1 ? " dollar" : " dollars");
      if (cents > 0) amount += (amount.isEmpty() ? "" : " and ") + number(cents) + (cents == 1 ? " cent" : " cents");
      prices.appendReplacement(result, amount);
    }
    return prices.appendTail(result).toString();
  }

  private UsAdPronunciation() {}
}

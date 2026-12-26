package dev.apksim.localefixture;

import android.app.Activity;
import android.app.LocaleManager;
import android.os.Bundle;
import android.os.LocaleList;

public class Main extends Activity {
  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    // scripts/check-launch-locale.sh: -Dlocalefixture.setLocale=TAG sets the app's own locale, as an app's
    // LocaleManager.setApplicationLocales does, and the slot keeps it for the next launch.
    String own = System.getProperty("localefixture.setLocale");
    if (own != null) getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(own));
    finish();
  }
}

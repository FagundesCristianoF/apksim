package dev.apksim;

import android.app.Application;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.webkit.IWebViewUpdateService;
import android.webkit.WebViewProviderInfo;
import android.webkit.WebViewProviderResponse;

/**
 * One fixed provider for framework queries during WebView preloading, and for WebView's own answer whichever engine draws the
 * pages (WebViews.webKit), which load without it.
 */
final class WebViewUpdateService implements IWebViewUpdateService {
  private final Application app;
  private final PackageInfo provider;
  private final android.os.Binder binder = new android.os.Binder();

  WebViewUpdateService(Application app, PackageInfo provider) {
    this.app = app;
    this.provider = provider;
    binder.attachInterface(this, "android.webkit.IWebViewUpdateService");
  }

  @Override public android.os.IBinder asBinder() { return binder; }
  @Override public String getCurrentWebViewPackageName() { return provider.packageName; }

  /** With its signer, which a device's names too, and which WebViewFactory compares with the installed package's. Read when asked for, not at the launch. */
  @Override public PackageInfo getCurrentWebViewPackage() {
    if (provider.signingInfo != null || provider.signatures != null) return provider;
    try {
      return app.getPackageManager().getPackageInfo(provider.packageName, PackageManager.GET_META_DATA
          | PackageManager.GET_SIGNATURES | PackageManager.GET_SIGNING_CERTIFICATES);
    } catch (PackageManager.NameNotFoundException e) {
      return provider;
    }
  }

  @Override public WebViewProviderResponse waitForAndGetProvider() {
    return new WebViewProviderResponse(getCurrentWebViewPackage(), WebViewProviderResponse.STATUS_SUCCESS);
  }
  @Override public WebViewProviderInfo getDefaultWebViewPackage() {
    return new WebViewProviderInfo(provider.packageName, "Android System WebView", true, false, new String[0]);
  }
  @Override public WebViewProviderInfo[] getValidWebViewPackages() {
    return new WebViewProviderInfo[] {getDefaultWebViewPackage()};
  }
  @Override public WebViewProviderInfo[] getAllWebViewPackages() { return getValidWebViewPackages(); }
  @Override public String changeProviderAndSetting(String requested) { return provider.packageName; }
  @Override public void notifyRelroCreationCompleted() {}
}

package dev.apksim;

import android.content.pm.PackageInfo;
import android.webkit.IWebViewUpdateService;
import android.webkit.WebViewProviderInfo;
import android.webkit.WebViewProviderResponse;

/** One fixed provider for framework queries during WebView preloading. Pages are the engine's of dev.apksim.web. */
final class WebViewUpdateService implements IWebViewUpdateService {
  private final PackageInfo provider;
  private final android.os.Binder binder = new android.os.Binder();

  WebViewUpdateService(PackageInfo provider) {
    this.provider = provider;
    binder.attachInterface(this, "android.webkit.IWebViewUpdateService");
  }

  @Override public android.os.IBinder asBinder() { return binder; }
  @Override public String getCurrentWebViewPackageName() { return provider.packageName; }

  /** With its signer, as WebView's own answer: WebViewFactory compares it with the installed package's. */
  @Override public PackageInfo getCurrentWebViewPackage() {
    PackageInfo current = android.webkit.WebView.getCurrentWebViewPackage();
    return current != null ? current : provider;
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

package net.likelion.spring4aws.infra.config;

import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.ui.UiAssetProvider;
import net.likelion.spring4aws.infra.config.properties.AppUiProperties;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppUiAssetProvider implements UiAssetProvider {

    private final AppUiProperties appUiProperties;

    @Override
    public String zeroBuildDistBaseUrl() {
        return appUiProperties.zeroBuildDistBaseUrl();
    }
}

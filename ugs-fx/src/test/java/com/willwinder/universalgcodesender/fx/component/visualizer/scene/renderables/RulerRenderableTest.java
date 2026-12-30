package com.willwinder.universalgcodesender.fx.component.visualizer.scene.renderables;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RulerRenderableTest {

    @Test
    public void labelStride_shouldSkipLabelsThatAreTooClose() {
        int stride = RulerRenderable.labelStride(10, 20);

        assertThat(stride).isEqualTo(4);
    }

    @Test
    public void labelStride_shouldSkipAllButTheFirstLabelWhenTheSpacingIsNotANumber() {
        int stride = RulerRenderable.labelStride(Double.NaN, 20);

        assertThat(stride).isEqualTo(20);
    }
}

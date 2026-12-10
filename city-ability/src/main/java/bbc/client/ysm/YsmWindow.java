package bbc.client.ysm;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

/**
 * YSM(Yes Steve Model) 이 플레이어를 그릴 때 넘겨받는 버퍼 공급자를 감쌈 — 처음 버퍼를 달라는 순간
 * (YSM 이 그 프레임의 뼈대 자세를 다 계산하고 막 그리려는 때) 에 한 번 부름. 그리는 것은 전부 원래 공급자로.
 * 착안: EpicYSM (Argorice, MIT) 의 같은 방식 — YSM 코드에 손대지 않고 그 렌더 호출 안에 창을 냄.
 */
public final class YsmWindow implements VertexConsumerProvider {
    private final VertexConsumerProvider delegate;
    private final Runnable first;
    private boolean opened;

    public YsmWindow(VertexConsumerProvider delegate, Runnable first) { this.delegate = delegate; this.first = first; }

    public boolean opened() { return opened; }

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        if (!opened) {
            opened = true;
            try { first.run(); } catch (Throwable t) { YsmProbe.LOG.warn("[bbc.ysm] 창 안에서 오류", t); }
        }
        return delegate.getBuffer(layer);
    }
}

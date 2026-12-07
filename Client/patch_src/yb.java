/**
 * ComponentFrontHolder:
 *  - Hosts UnderScreenNotify (ack), Alert/Toast Notify (acj), and OnScreenNotify marquee (aci).
 *  - Note: World overheads (yj/ya) and damage numbers (acm/acn) were moved into WorldLayerPipeline Z10;
 *    OnScreenNotify marquee (aci) renders on Stage at Z12 via UiStageLayerPipeline.MarqueeStageActor.
 */
public class yb extends xv<ajx> {
    public yb(ajx screen) {
        super(screen);
    }

    @Override
    protected void a(xx args) {
        this.a(new xv[]{new ack((ajx) this.b)});
        this.a(new xv[]{new acj((ajx) this.b)});
        this.a(new xv[]{new aci((ajx) this.b)});
    }
}

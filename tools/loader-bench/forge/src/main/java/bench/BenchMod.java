package bench;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(modid = "loaderbench", name = "Loader Bench", version = "1.0", clientSideOnly = true)
public class BenchMod {
    @Mod.EventHandler
    public void init(FMLInitializationEvent e) { FMLCommonHandler.instance().bus().register(this); }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent e) { if (e.phase == TickEvent.Phase.END) Bench.frame(); }
}

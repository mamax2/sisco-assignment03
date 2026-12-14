package sisco.ass03.rx;

import javax.swing.SwingUtilities;

import sisco.ass03.rx.gui.InventoryController;
import sisco.ass03.rx.gui.InventoryView;
import sisco.ass03.rx.lib.ReactiveMyLib;


public class GuiMain {

    public static void main(String[] args) {
        InventoryController controller = new InventoryController(new ReactiveMyLib());
        SwingUtilities.invokeLater(() -> {
            InventoryView view = new InventoryView(controller::start, controller::stop);
            controller.attach(view);
            view.setVisible(true);
        });
    }
}

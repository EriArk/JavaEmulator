/* Copyright 2026. Licensed under the Apache License, Version 2.0. */
package ru.playsoftware.j2meloader.input;

import android.app.Activity;
import java.util.function.Consumer;
import ru.playsoftware.j2meloader.config.GameRecovery;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.applist.SetupReport;
import ru.playsoftware.j2meloader.R;

/** Presentation only: each engine owns stopping its old session before retrying. */
public final class GameFailureDialog {
    public static GameMenuDialog show(Activity host, String game, String reason,
                                      Runnable retry, Runnable leave) {
        return show(host, game, reason, retry, leave, null, null);
    }

    public static GameMenuDialog show(Activity host, String game, String reason, Runnable retry,
                                      Runnable leave, ProfileModel saved, Consumer<ProfileModel> recover) {
        GameMenuDialog menu = new GameMenuDialog(host, game);
        menu.useEdgePanel();
        menu.setCanceledOnTouchOutside(false);
        menu.show();
        boolean[] chosen = {false};
        Consumer<Runnable> choose = action -> {
            if (chosen[0]) return;
            chosen[0] = true;
            menu.dismiss();
            action.run();
        };
        Runnable exit = () -> choose.accept(leave);
        menu.setOnCancelListener(d -> exit.run());
        Runnable main = new Runnable() {
            @Override public void run() {
                menu.confirmationPage(menu.text(R.string.game_failure_title));
                if (retry != null) {
                    menu.message(menu.text(recover != null && GameRecovery.available(saved)
                            ? R.string.recovery_retry : R.string.game_failure_body));
                    menu.action(menu.text(R.string.compatibility_test_retry), android.R.drawable.ic_popup_sync,
                            () -> choose.accept(retry));
                }
                if (retry == null && reason != null && !reason.trim().isEmpty()) menu.message(detail(reason));
                if (recover != null) GameRecovery.offer(menu, saved,
                        trial -> choose.accept(() -> recover.accept(trial)), this);
                menu.action(menu.text(R.string.game_exit), android.R.drawable.ic_menu_close_clear_cancel, exit);
                if (retry == null) SetupReport.launch(menu, reason);
                else menu.action(menu.text(R.string.recovery_details), android.R.drawable.ic_menu_info_details, () -> {
                    menu.page(menu.text(R.string.recovery_details));
                    SetupReport.launch(menu, reason);
                    if (reason != null && !reason.trim().isEmpty()) menu.message(detail(reason));
                    menu.setBackAction(this);
                });
                menu.setBackAction(exit);
            }
        };
        main.run();
        return menu;
    }

    static String detail(String reason) {
        String text = reason.trim();
        return text.length() <= 1200 ? text : text.substring(0, 1200) + "...";
    }

    private GameFailureDialog() { }
}

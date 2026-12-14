/*
 * Copyright (C) 2026 Jean-Pierre Rasquin
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package org.pocketworkstation.pckeyboard;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

/**
 * The app's Application object. On Onyx Boox devices it unlocks Android's hidden APIs
 * for this app, which the Onyx SDK needs for its refresh modes (see {@link OnyxRefresh}).
 * Elsewhere it does nothing.
 */
public class HKApplication extends Application {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        if (OnyxRefresh.available()) {
            try {
                HiddenApiBypass.addHiddenApiExemptions("");
            } catch (Throwable t) {
                Log.w("HK/HKApplication", "Could not unlock hidden APIs", t);
            }
        }
    }
}

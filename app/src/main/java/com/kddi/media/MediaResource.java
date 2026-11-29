/*
 * Copyright 2021 ohayoyogi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kddi.media;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.microedition.media.MMFConverter;
import javax.microedition.media.Manager;
import javax.microedition.media.MediaException;
import javax.microedition.media.Player;
import javax.microedition.util.ContextHolder;

import ru.playsoftware.j2meloader.util.IOUtils;

public class MediaResource {

	private Player player;
	private String type;

	public Player _getPlayer() {
		// workaround
		return this.player;
	}

    public MediaResource(String url) {
        type = "devm39z";
        String path = url.startsWith("resource://") ? url.substring(11) : url;
        try (InputStream stream = ContextHolder.getResourceAsStream(null, path)) {
            if (stream != null) load(IOUtils.toByteArray(stream));
        } catch (IOException e) {
            android.util.Log.w("KDDI", "Cannot read " + path, e);
        }
    }

    public MediaResource(byte[] resource, String disposition) {
        type = disposition;
        load(resource);
    }

    private void load(byte[] data) {
        if (data == null || data.length < 4) return;
        String signature = new String(data, 0, 4, java.nio.charset.StandardCharsets.US_ASCII);
        try {
            String mime;
            if ("MMMD".equals(signature)) {
                data = new MMFConverter().convertToMDI(data);
                mime = "audio/midi";
            } else if ("MThd".equals(signature)) {
                mime = "audio/midi";
            } else if ("RIFF".equals(signature) && data.length >= 12) {
                String format = new String(data, 8, 4, java.nio.charset.StandardCharsets.US_ASCII);
                if ("QLCM".equals(format)) {
                    data = QcelpSound.wave(data);
                    mime = "audio/wav";
                }
                else if ("WAVE".equals(format)) mime = "audio/wav";
                else return;
            } else return;
            Player candidate = Manager.createPlayer(new ByteArrayInputStream(data), mime);
            try {
                candidate.realize();
                player = candidate;
            } finally {
                if (player == null) candidate.close();
            }
        } catch (Exception e) {
            android.util.Log.w("KDDI", "Cannot play " + signature + " resource", e);
        }
    }

	public MediaPlayerBox[] getPlayer() {
		return new MediaPlayerBox[]{};
	}

	public String getType() {
		return this.type;
	}

	public void dispose() {
		if (this.player != null) {
			this.player.close();
			this.player = null;
		}
	}

	@Override
	public String toString() {
		return super.toString();
	}
}

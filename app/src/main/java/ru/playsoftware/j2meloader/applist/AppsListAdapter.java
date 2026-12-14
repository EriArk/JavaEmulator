/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2018 Nikita Shakarun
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

package ru.playsoftware.j2meloader.applist;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Filter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.ModernPopup;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.databinding.ListRowJarBinding;

public class AppsListAdapter extends RecyclerView.Adapter<AppsListAdapter.ViewHolder> {
	public static final int MODE_GALLERY = 0;
	public static final int MODE_LIST = 1;
	public static final int MODE_GRID = 2;
	public static final int CATEGORY_LIBRARY = 0;
	public static final int CATEGORY_RECENT = 1;
	public static final int CATEGORY_FAVORITES = 2;

	interface Listener {
		void onAppClicked(AppItem item);
		void onAppFocused(AppItem item);
		void onAppActionsRequested(View anchor, AppItem item);
		default void onItemsFiltered() { }
	}

	private final Listener listener;
	private final Listener filteredListener;
	private List<AppItem> list = new ArrayList<>();
	private List<AppItem> filteredList = new ArrayList<>();
	private final AppFilter appFilter = new AppFilter();
	private GameGenres genres;
    private java.util.Set<String> genreFilter = java.util.Collections.emptySet();
    synchronized void genres(GameGenres index, java.util.Set<String> tags) {
        genres = index;
        genreFilter = new java.util.HashSet<>(tags);
        setSearchQuery(filterConstraint);
    }
    private String filterConstraint = "";
	private int displayMode = MODE_GALLERY;
	private int category = CATEGORY_LIBRARY;
	private int platform;
	private int generation;
	public synchronized void setQuery(int category, int platform, int generation, String query) {
		this.category = category;
		this.platform = platform;
		this.generation = generation;
		filterConstraint = query == null ? "" : query;
		filterGeneration++;
		appFilter.filter(filterConstraint);
	}
	private long filterGeneration;
	private long publishedGeneration = -1;
	public void restoreSelection(String path) { focusedPath = path; }
	private int availableHeight = Integer.MAX_VALUE;
	private LibraryLayout layout;
	public void setLibraryLayout(LibraryLayout value) {
		if (layout != null && layout.artWidth == value.artWidth && layout.artHeight == value.artHeight
				&& layout.columns == value.columns && layout.format == value.format) return;
		layout = value;
		notifyDataSetChanged();
	}
	private boolean compact;
	private String focusedPath;

	public void setCompact(boolean value) {
		if (compact != value) { compact = value; notifyDataSetChanged(); }
	}

	public void setAvailableHeight(int height) {
		int bounded = Math.max(1, height);
		if (availableHeight != bounded || layout != null) {
			availableHeight = bounded;
			layout = null;
			notifyDataSetChanged();
		}
	}

	public AppsListAdapter(Listener listener) {
		filteredListener = listener;
		this.listener = new Listener() {
			public void onAppClicked(AppItem item) { if (publishedGeneration == filterGeneration) listener.onAppClicked(item); }
			public void onAppFocused(AppItem item) {
				if (publishedGeneration != filterGeneration) return;
				focusedPath = item == null ? null : item.getPath();
				listener.onAppFocused(item);
			}
			public void onAppActionsRequested(View anchor, AppItem item) {
				if (publishedGeneration == filterGeneration) listener.onAppActionsRequested(anchor, item);
			}
			public void onItemsFiltered() { listener.onItemsFiltered(); }
		};
		setHasStableIds(true);
	}

	@Override public long getItemId(int position) {
		AppItem item = filteredList.get(position);
		int platform = item instanceof ExternalLibrary.Item ? ((ExternalLibrary.Item) item).platformId() : 0;
		return ((long) platform << 32) | Integer.toUnsignedLong(item.getId());
	}


	@Override
	public int getItemCount() {
		return filteredList.size();
	}

	int gameCount() {
		return LibraryQuery.gameCount(filteredList);
	}

	public AppItem getItem(int position) {
		return filteredList.get(position);
	}

	public AppItem getFirstItem() {
		return filteredList.isEmpty() ? null : filteredList.get(0);
	}

	public void setDisplayMode(int displayMode) {
		if (this.displayMode == displayMode) {
			return;
		}
		this.displayMode = displayMode;
		notifyDataSetChanged();
	}

	public int getDisplayMode() {
		return displayMode;
	}

	public synchronized void setCategory(int category) {
		this.category = category;
		filterGeneration++;
		appFilter.filter(filterConstraint);
	}

	public synchronized void setPlatform(int platform) {
		this.platform = platform;
		filterGeneration++;
		appFilter.filter(filterConstraint);
	}

	@NonNull
	@Override
	public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		ListRowJarBinding binding = ListRowJarBinding.inflate(
				LayoutInflater.from(parent.getContext()), parent, false);
		return new ViewHolder(binding);
	}

	@Override
	public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
		AppItem item = filteredList.get(position);
		holder.bind(item, displayMode, availableHeight, compact, layout, listener, platform == 0);
	}

	public synchronized void setItems(List<AppItem> items) {
		list = new ArrayList<>(items);
		filterGeneration++;
		appFilter.filter(filterConstraint);
	}

	public synchronized void setSearchQuery(CharSequence query) {
		// Store the requested query before asynchronous database/filter callbacks can arrive.
		filterConstraint = query == null ? "" : query.toString();
		filterGeneration++;
		appFilter.filter(filterConstraint);
	}

	static class ViewHolder extends RecyclerView.ViewHolder {
		private final ListRowJarBinding binding;
		private final ModernPopup style;
		private int styledMode = -1;

		private ViewHolder(ListRowJarBinding binding) {
			super(binding.getRoot());
			this.binding = binding;
			binding.rowRoot.setFocusableInTouchMode(true);
			binding.rowRoot.setOnTouchListener((view, event) -> {
				// Otherwise View consumes the first tap to acquire controller-compatible focus.
				if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) view.requestFocus();
				return false;
			});
			style = ModernPopup.forContext(binding.rowRoot.getContext());
			if (style != null) {
				binding.name.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
			} else {
				binding.rowRoot.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(
						binding.getRoot().getContext(), ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.CARD));
				binding.name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
			}
			binding.rowRoot.setForeground(null);
			binding.rowRoot.setDefaultFocusHighlightEnabled(false);
			binding.artContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
			binding.icon.setBackgroundColor(android.graphics.Color.TRANSPARENT);
			binding.author.setTypeface(android.graphics.Typeface.DEFAULT);
		}

		private void bind(AppItem item, int displayMode, int availableHeight, boolean compact, LibraryLayout layout, Listener listener, boolean showPlatform) {
			applyMode(displayMode, availableHeight, compact, layout);
			boolean gallery = displayMode == MODE_GALLERY;
			int iconSize = iconBitmapSize(displayMode);
			int coverEdge = dp(layout == null ? 216 : Math.max(layout.artWidth, layout.artHeight));
			Bitmap art = gallery ? IconArtUtils.decodeForDisplay(item.getCoverPathExt(), coverEdge) : null;
			if (art == null) {
				Bitmap icon = IconArtUtils.loadLargeIcon(item.getImagePathExt(), iconSize);
				if (style != null) {
					// Prefer real artwork in every mode. Only Classic draws a patterned placeholder.
					art = icon;
					if (art == null && !gallery) art = IconArtUtils.decodeForDisplay(item.getCoverPathExt(), iconSize);
					if (art == null) art = IconArtUtils.initials(item.getTitle(), iconSize,
							ru.playsoftware.j2meloader.ui.AppPalette.color(binding.name.getContext(), R.color.text_secondary));
				} else if (gallery) {
					art = IconArtUtils.createFallback(item.getTitle(),
							dp(layout == null ? 216 : layout.artWidth), dp(layout == null ? 128 : layout.artHeight), icon);
				} else {
					art = icon != null ? icon : IconArtUtils.createFallback(item.getTitle(), iconSize, iconSize, null);
				}
			}
			if (gallery) {
				BitmapDrawable cover = new BitmapDrawable(binding.getRoot().getResources(), art);
				cover.setFilterBitmap(false);
				binding.cover.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
				binding.cover.setImageDrawable(cover);
				binding.icon.setImageDrawable(null);
			} else {
				binding.cover.setImageDrawable(null);
				binding.icon.setImageBitmap(art);
			}
			binding.cover.setVisibility(gallery ? View.VISIBLE : View.GONE);
			binding.icon.setVisibility(gallery ? View.GONE : View.VISIBLE);
			binding.name.setText(item.getTitle());
			binding.name.setTextSize(15);
			binding.name.setMinLines(displayMode == MODE_LIST || (showPlatform && style == null) ? 1 : 2);
			binding.author.setVisibility(displayMode == MODE_LIST || showPlatform ? View.VISIBLE : View.GONE);
			binding.author.setGravity(displayMode == MODE_LIST ? android.view.Gravity.START : android.view.Gravity.CENTER_HORIZONTAL);
			binding.author.setTextSize(showPlatform ? 12 : 10);
			binding.appVersion.setVisibility(View.GONE);
			if (showPlatform) {
				String platform = LibraryQuery.PLATFORMS[LibraryQuery.platform(item)];
				if (item.isFavorite()) {
					android.text.SpannableString caption = new android.text.SpannableString("♥  " + platform);
					caption.setSpan(new android.text.style.ForegroundColorSpan(ModernHome.accent(binding.author.getContext())),
							0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
					binding.author.setText(caption);
				} else binding.author.setText(platform);
			} else binding.author.setText(item.getAuthor() == null ? "" : item.getAuthor());
			binding.appVersion.setText(item.getVersion() == null ? "" : item.getVersion());
			binding.getRoot().setOnClickListener(v -> listener.onAppClicked(item));
			binding.getRoot().setOnLongClickListener(v -> {
				listener.onAppActionsRequested(v, item);
				return true;
			});
			binding.getRoot().setOnFocusChangeListener((v, hasFocus) -> {
				if (hasFocus) {
					listener.onAppFocused(item);
				}
			});
		}

		private void applyMode(int mode, int availableHeight, boolean compact, LibraryLayout layout) {
			binding.name.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
			binding.name.setGravity(mode == MODE_LIST ? android.view.Gravity.START :
					style == null ? android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.CENTER);
			LinearLayout root = binding.rowRoot;
			if (style != null && styledMode != mode) {
				if (mode == MODE_LIST) style.row(root);
				else style.gameCard(root);
				styledMode = mode;
			}
			FrameLayout art = binding.artContainer;
			LinearLayout text = binding.textColumn;
			int pad = dp(compact && mode == MODE_LIST ? 4 : 7);
			root.setPadding(pad, pad, pad, pad);
			ViewGroup.MarginLayoutParams itemLp = getMarginLayoutParams(root);
			itemLp.setMargins(dp(4), dp(4), dp(4), dp(4));
			root.setLayoutParams(itemLp);
			if (mode == MODE_LIST) {
				root.setOrientation(LinearLayout.HORIZONTAL);
				LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(dp(compact ? 52 : 72), dp(compact ? 52 : 72));
				artLp.setMargins(0, 0, dp(10), 0);
				art.setLayoutParams(artLp);
				LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0,
						ViewGroup.LayoutParams.WRAP_CONTENT, 1);
				textLp.setMargins(0, 0, 0, 0);
				text.setLayoutParams(textLp);
				binding.icon.setPadding(dp(3), dp(3), dp(3), dp(3));
				binding.icon.setLayoutParams(centerIconParams(dp(compact ? 48 : 64)));
				binding.name.setMaxLines(1);
			} else {
				root.setOrientation(LinearLayout.VERTICAL);
				float font = Math.max(1, root.getResources().getConfiguration().fontScale);
				int artBudget = Math.max(16, availableHeight - Math.round(30 + 44 * font));
				int artHeight = dp(layout == null ? Math.min(mode == MODE_GALLERY ? 154 : 116, artBudget) : layout.artHeight);
				LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(
						mode == MODE_GALLERY && layout != null ? dp(layout.artWidth) : ViewGroup.LayoutParams.MATCH_PARENT, artHeight);
				artLp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
				artLp.setMargins(0, 0, 0, 0);
				art.setLayoutParams(artLp);
				LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				textLp.setMargins(0, dp(8), 0, 0);
				text.setLayoutParams(textLp);
				binding.icon.setPadding(dp(3), dp(3), dp(3), dp(3));
				binding.icon.setLayoutParams(centerIconParams(Math.min(dp(108), artHeight - dp(8))));
				binding.name.setMaxLines(2);
			}
		}

		private ViewGroup.MarginLayoutParams getMarginLayoutParams(View view) {
			ViewGroup.LayoutParams lp = view.getLayoutParams();
			if (lp instanceof ViewGroup.MarginLayoutParams) {
				return (ViewGroup.MarginLayoutParams) lp;
			}
			return new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT);
		}

		private FrameLayout.LayoutParams centerIconParams(int size) {
			FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
			lp.gravity = android.view.Gravity.CENTER;
			return lp;
		}

		private int iconBitmapSize(int mode) {
			if (mode == MODE_LIST) {
				return dp(58);
			}
			return dp(108);
		}

		private int dp(int value) {
			float density = binding.getRoot().getResources().getDisplayMetrics().density;
			return Math.round(value * density);
		}
	}

	private class AppFilter extends Filter {
		private class Snapshot {
			final long generation;
			final List<AppItem> items;
			Snapshot(long generation, List<AppItem> items) { this.generation = generation; this.items = items; }
		}

		@Override
		protected FilterResults performFiltering(CharSequence constraint) {
			FilterResults results = new FilterResults();
			List<AppItem> source;
			int requestedCategory, requestedPlatform, requestedGeneration;
			String query;
			long generation;
            GameGenres index;
            java.util.Set<String> tags;
            synchronized (AppsListAdapter.this) {
				source = new ArrayList<>(list);
                index = genres;
                tags = genreFilter;
				requestedCategory = category; requestedPlatform = platform;
				requestedGeneration = AppsListAdapter.this.generation;
				query = filterConstraint; generation = filterGeneration;
			}
			List<AppItem> resultList = LibraryQuery.select(source, requestedCategory, requestedPlatform, requestedGeneration, query, index, tags);
			results.count = resultList.size();
			results.values = new Snapshot(generation, resultList);
			return results;
		}

		@Override
		protected void publishResults(CharSequence constraint, FilterResults results) {
			if (results.values instanceof Snapshot) {
				Snapshot snapshot = (Snapshot) results.values;
				if (snapshot.generation != filterGeneration) return;
				publishedGeneration = snapshot.generation;
				filteredList = snapshot.items;
				AppItem selected = getFirstItem();
				for (AppItem item : filteredList) {
					if (item.getPath().equals(focusedPath)) { selected = item; break; }
				}
				filteredListener.onAppFocused(selected);
				notifyDataSetChanged();
				listener.onItemsFiltered();
			} else {
				notifyDataSetChanged();
			}
		}
	}
}

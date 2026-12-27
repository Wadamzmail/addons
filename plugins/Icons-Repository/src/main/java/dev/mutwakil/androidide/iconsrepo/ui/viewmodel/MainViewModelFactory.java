package dev.mutwakil.androidide.iconsrepo.ui.viewmodel;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import dev.mutwakil.androidide.iconsrepo.data.repository.IconRepository;

public class MainViewModelFactory implements ViewModelProvider.Factory {

    private final IconRepository repository;

    public MainViewModelFactory(@NonNull IconRepository repository) {
        this.repository = repository;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(MainViewModel.class)) {
            return (T) new MainViewModel(repository);
        }
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }
}
